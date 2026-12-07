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
@RequestMapping("/api/v1/trips/{tripId}/leader")
public class TripLeaderTransferController {

    private final TripLeaderControlService leaderControlService;

    public TripLeaderTransferController(
            TripLeaderControlService leaderControlService) {
        this.leaderControlService = leaderControlService;
    }

    @PutMapping("/{userId}")
    public Mono<Map<String, Object>> transferLeadership(
            @PathVariable Long tripId,
            @PathVariable Long userId) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                                    leaderControlService.transferLeadership(
                                            tripId, userId, email))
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