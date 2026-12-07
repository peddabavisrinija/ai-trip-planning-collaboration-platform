package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ChatReactionResponse;
import com.tripwarroom.tripplanner.entity.ChatMessage;
import com.tripwarroom.tripplanner.entity.ChatReaction;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.ChatMessageRepository;
import com.tripwarroom.tripplanner.repository.ChatReactionRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TripChatReactionService {

    private final ChatMessageRepository messageRepository;
    private final ChatReactionRepository reactionRepository;
    private final UserRepository userRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;
    private final ChatEmojiCatalog emojiCatalog;

    public TripChatReactionService(
            ChatMessageRepository messageRepository,
            ChatReactionRepository reactionRepository,
            UserRepository userRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher,
            ChatEmojiCatalog emojiCatalog) {

        this.messageRepository = messageRepository;
        this.reactionRepository = reactionRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
        this.emojiCatalog = emojiCatalog;
    }

    @Transactional
    public ChatReactionResponse addOrUpdateReaction(
            Long tripId, Long messageId, String email, String emoji) {

        authorizationService.requireUnmutedMembership(tripId, email);

        if (emoji == null || emoji.isBlank()) {
            throw new IllegalArgumentException(
                    "Reaction emoji is required");
        }

        String cleanedEmoji = emoji.trim();

        if (!emojiCatalog.isSupported(cleanedEmoji)) {
            throw new IllegalArgumentException(
                    "Unsupported emoji. Please select an emoji from the catalogue.");
        }

        ChatMessage message = messageRepository.findById(messageId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Message not found"));

        if (!message.getTrip().getId().equals(tripId)) {
            throw new IllegalArgumentException(
                    "Message does not belong to this trip");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        ChatReaction reaction = reactionRepository
                .findByMessage_IdAndUser_Id(messageId, user.getId())
                .orElseGet(ChatReaction::new);

        boolean isNew = reaction.getId() == null;

        reaction.setMessage(message);
        reaction.setUser(user);
        reaction.setEmoji(cleanedEmoji);

        ChatReaction saved = reactionRepository.saveAndFlush(reaction);

        ChatReactionResponse response = toResponse(saved, tripId);

        publish(
                isNew ? "chat.reaction.added" : "chat.reaction.updated",
                response
        );

        return response;
    }

    @Transactional
    public void removeReaction(
            Long tripId, Long messageId, String email) {

        authorizationService.requireUnmutedMembership(tripId, email);

        ChatMessage message = messageRepository.findById(messageId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Message not found"));

        if (!message.getTrip().getId().equals(tripId)) {
            throw new IllegalArgumentException(
                    "Message does not belong to this trip");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        ChatReaction reaction = reactionRepository
                .findByMessage_IdAndUser_Id(messageId, user.getId())
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "You have not reacted to this message"));

        ChatReactionResponse response = toResponse(reaction, tripId);

        reactionRepository.delete(reaction);
        reactionRepository.flush();

        publish("chat.reaction.removed", response);
    }

    private ChatReactionResponse toResponse(
            ChatReaction reaction, Long tripId) {

        return new ChatReactionResponse(
                reaction.getId(),
                reaction.getMessage().getId(),
                tripId,
                reaction.getUser().getEmail(),
                reaction.getEmoji(),
                reaction.getCreatedAt()
        );
    }

    private void publish(
            String type, ChatReactionResponse response) {

        String json = "{\"type\":\"" + type + "\","
                + "\"reactionId\":" + response.reactionId() + ","
                + "\"messageId\":" + response.messageId() + ","
                + "\"tripId\":" + response.tripId() + ","
                + "\"userEmail\":\"" + escape(response.userEmail()) + "\","
                + "\"emoji\":\"" + escape(response.emoji()) + "\"}";

        eventPublisher.publishRawAfterCommit(response.tripId(), json);
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
