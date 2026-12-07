package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.service.TripLeaderControlService;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/members")
public class TripLeaderControlController {

    private final TripLeaderControlService leaderControlService;

    public TripLeaderControlController(
            TripLeaderControlService leaderControlService) {
        this.leaderControlService = leaderControlService;
    }

    @PutMapping("/{userId}/mute")
    public Mono<Map<String, Object>> muteParticipant(
            @PathVariable Long tripId, @PathVariable Long userId) {
        return updateMute(tripId, userId, true);
    }

    @DeleteMapping("/{userId}/mute")
    public Mono<Map<String, Object>> unmuteParticipant(
            @PathVariable Long tripId, @PathVariable Long userId) {
        return updateMute(tripId, userId, false);
    }

    @DeleteMapping("/{userId}")
    public Mono<Map<String, Object>> removeParticipant(
            @PathVariable Long tripId, @PathVariable Long userId) {
        return authenticatedAction(email ->
                leaderControlService.removeParticipant(
                        tripId, userId, email));
    }

    private Mono<Map<String, Object>> updateMute(
            Long tripId, Long userId, boolean muted) {
        return authenticatedAction(email ->
                leaderControlService.setMuted(
                        tripId, userId, email, muted));
    }

    private Mono<Map<String, Object>> authenticatedAction(
            java.util.function.Function<String, Map<String, Object>> action) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> action.apply(email))
                            .subscribeOn(Schedulers.boundedElastic())
                            .onErrorMap(
                                    AccessDeniedException.class,
                                    error -> new ResponseStatusException(
                                            HttpStatus.FORBIDDEN,
                                            error.getMessage()))
                            .onErrorMap(
                                    IllegalArgumentException.class,
                                    error -> new ResponseStatusException(
                                            HttpStatus.BAD_REQUEST,
                                            error.getMessage()));
                });
    }
}