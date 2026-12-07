package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.TripAnalyticsResponse;
import com.tripwarroom.tripplanner.service.TripDashboardAnalyticsService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.web.bind.annotation.*;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/analytics")
public class TripAnalyticsController {

    private final TripDashboardAnalyticsService analyticsService;

    public TripAnalyticsController(
            TripDashboardAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping
    public Mono<ResponseEntity<TripAnalyticsResponse>> getAnalytics(
            @PathVariable Long tripId) {

        return ReactiveSecurityContextHolder.getContext()
            .map(SecurityContext::getAuthentication)
            .map(authentication -> authentication.getName())
            .flatMap(email ->
                Mono.fromCallable(() ->
                    analyticsService.getAnalytics(tripId, email))
                    .subscribeOn(Schedulers.boundedElastic())
                    .map(ResponseEntity::ok)
            );
    }
}