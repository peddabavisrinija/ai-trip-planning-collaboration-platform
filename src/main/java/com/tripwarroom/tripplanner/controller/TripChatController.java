package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.ChatMessageResponse;
import com.tripwarroom.tripplanner.dto.ChatReactionResponse;
import com.tripwarroom.tripplanner.service.TripChatService;
import com.tripwarroom.tripplanner.service.TripChatReactionService;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/chat")
public class TripChatController {

    private final TripChatService chatService;
    private final TripChatReactionService reactionService;

    public TripChatController(
            TripChatService chatService,
            TripChatReactionService reactionService) {
        this.chatService = chatService;
        this.reactionService = reactionService;
    }

    @GetMapping
    public Mono<List<ChatMessageResponse>> getHistory(
            @PathVariable Long tripId) {

        return authenticatedEmail()
                .flatMap(email -> Mono.fromCallable(
                        () -> chatService.getHistory(tripId, email))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    @PostMapping
    public Mono<ChatMessageResponse> sendMessage(
            @PathVariable Long tripId,
            @RequestBody Map<String, String> request) {

        return authenticatedEmail()
                .flatMap(email -> Mono.fromCallable(
                        () -> chatService.sendMessage(
                                tripId, email, request.get("content")))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    @PostMapping("/{messageId}/reactions")
    public Mono<ChatReactionResponse> addReaction(
            @PathVariable Long tripId,
            @PathVariable Long messageId,
            @RequestBody Map<String, String> request) {

        return authenticatedEmail()
                .flatMap(email -> Mono.fromCallable(
                        () -> reactionService.addOrUpdateReaction(
                                tripId, messageId, email,
                                request.get("emoji")))
                        .subscribeOn(Schedulers.boundedElastic())
                        .onErrorMap(
                                IllegalArgumentException.class,
                                exception -> new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        exception.getMessage()
                                )
                        ));
    }
    @DeleteMapping("/{messageId}/reactions")
    public Mono<Void> removeReaction(
            @PathVariable Long tripId,
            @PathVariable Long messageId) {

        return authenticatedEmail()
                .flatMap(email -> Mono.<Void>fromRunnable(
                        () -> reactionService.removeReaction(
                                tripId, messageId, email))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    private Mono<String> authenticatedEmail() {
        return ReactiveSecurityContextHolder.getContext()
                .map(context -> context.getAuthentication().getName())
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")));
    }
}