package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.TripConflictResponse;
import com.tripwarroom.tripplanner.service.TripConflictTrackingService;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/conflicts")
public class TripConflictController {

    private final TripConflictTrackingService conflictTrackingService;

    public TripConflictController(
            TripConflictTrackingService conflictTrackingService) {
        this.conflictTrackingService = conflictTrackingService;
    }

    @GetMapping
    public Mono<List<TripConflictResponse>> getConflictHistory(
            @PathVariable Long tripId) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            conflictTrackingService.getConflictHistory(
                                    tripId, email
                            )
                    ).subscribeOn(Schedulers.boundedElastic());
                });
    }
}