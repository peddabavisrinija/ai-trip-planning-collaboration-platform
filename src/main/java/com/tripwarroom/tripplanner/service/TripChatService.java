package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ChatMessageResponse;
import com.tripwarroom.tripplanner.dto.ChatReactionResponse;
import com.tripwarroom.tripplanner.entity.ChatMessage;
import com.tripwarroom.tripplanner.entity.ChatReaction;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.ChatMessageRepository;
import com.tripwarroom.tripplanner.repository.ChatReactionRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TripChatService {

    private final ChatMessageRepository chatRepository;
    private final ChatReactionRepository reactionRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;

    public TripChatService(
            ChatMessageRepository chatRepository,
            ChatReactionRepository reactionRepository,
            TripRepository tripRepository,
            UserRepository userRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher) {
        this.chatRepository = chatRepository;
        this.reactionRepository = reactionRepository;
        this.tripRepository = tripRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getHistory(
            Long tripId, String email) {

        authorizationService.requireMembership(tripId, email);

        List<ChatMessage> messages = chatRepository
                .findTop100ByTrip_IdOrderByCreatedAtAsc(tripId);

        if (messages.isEmpty()) {
            return List.of();
        }

        List<Long> messageIds = messages.stream()
                .map(ChatMessage::getId)
                .toList();

        Map<Long, List<ChatReactionResponse>> reactionsByMessage =
                reactionRepository.findByMessage_IdIn(messageIds)
                        .stream()
                        .map(reaction -> toReactionResponse(
                                reaction, tripId))
                        .collect(Collectors.groupingBy(
                                ChatReactionResponse::messageId));

        return messages.stream()
                .map(message -> toResponse(
                        message,
                        reactionsByMessage.getOrDefault(
                                message.getId(), List.of())))
                .toList();
    }

    @Transactional
    public ChatMessageResponse sendMessage(
            Long tripId, String email, String content) {

        authorizationService.requireUnmutedMembership(tripId, email);

        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException(
                    "Chat message cannot be empty");
        }

        String cleaned = content.trim();

        if (cleaned.length() > 2000) {
            throw new IllegalArgumentException(
                    "Chat message cannot exceed 2000 characters");
        }

        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        User sender = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        ChatMessage message = new ChatMessage();
        message.setTrip(trip);
        message.setSender(sender);
        message.setContent(cleaned);

        ChatMessage saved = chatRepository.saveAndFlush(message);

        ChatMessageResponse response = toResponse(
                saved, List.of());

        eventPublisher.publishRawAfterCommit(tripId, toJson(response));

        return response;
    }

    private ChatMessageResponse toResponse(
            ChatMessage message,
            List<ChatReactionResponse> reactions) {

        return new ChatMessageResponse(
                message.getId(),
                message.getTrip().getId(),
                message.getSender().getFullName(),
                message.getSender().getEmail(),
                message.getContent(),
                message.getCreatedAt(),
                reactions
        );
    }

    private ChatReactionResponse toReactionResponse(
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

    private String toJson(ChatMessageResponse message) {
        return "{\"type\":\"chat.message\","
                + "\"id\":" + message.id() + ","
                + "\"tripId\":" + message.tripId() + ","
                + "\"senderName\":\"" + escape(message.senderName()) + "\","
                + "\"senderEmail\":\"" + escape(message.senderEmail()) + "\","
                + "\"content\":\"" + escape(message.content()) + "\","
                + "\"createdAt\":\"" + message.createdAt() + "\"}";
    }

    private String escape(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
