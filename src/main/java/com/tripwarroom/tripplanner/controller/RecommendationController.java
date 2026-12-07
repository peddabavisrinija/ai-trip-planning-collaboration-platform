package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.RecommendationRequest;
import com.tripwarroom.tripplanner.dto.RecommendationResponse;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.service.RecommendationService;
import com.tripwarroom.tripplanner.service.TripAnalyticsService;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final TripAnalyticsService analyticsService;

    // Compatibility constructor for existing controller tests.
    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
        this.analyticsService = null;
    }

    @Autowired
    public RecommendationController(
            RecommendationService recommendationService,
            TripAnalyticsService analyticsService) {
        this.recommendationService = recommendationService;
        this.analyticsService = analyticsService;
    }

    @PostMapping
    public Mono<ResponseEntity<RecommendationResponse>> recommend(
            @PathVariable Long tripId,
            @Valid @RequestBody RecommendationRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        try {
                            RecommendationResponse response =
                                    recommendationService.recommend(
                                            tripId, email, request);

                            // Persist an impression for each returned venue.
                            if (analyticsService != null
                                    && response.getRecommendations() != null) {
                                for (RecommendationResponse.Candidate candidate
                                        : response.getRecommendations()) {
                                    analyticsService.recordEvent(
                                            tripId,
                                            email,
                                            EventType.RECOMMENDATION_VIEWED,
                                            null,
                                            String.valueOf(candidate.venueId()));
                                }
                            }

                            return ResponseEntity.ok(response);

                        } catch (IllegalArgumentException exception) {
                            throw toHttpException(exception);
                        }
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }

    @PostMapping("/{venueId}/interaction")
    public Mono<ResponseEntity<Map<String, Object>>> recordInteraction(
            @PathVariable Long tripId,
            @PathVariable Long venueId,
            @RequestParam String action) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        if (analyticsService == null) {
                            throw new ResponseStatusException(
                                    HttpStatus.SERVICE_UNAVAILABLE,
                                    "Recommendation interaction tracking is unavailable.");
                        }

                        EventType eventType;

                        if ("SELECTED".equalsIgnoreCase(action)) {
                            eventType = EventType.RECOMMENDATION_SELECTED;
                        } else if ("DISMISSED".equalsIgnoreCase(action)) {
                            eventType = EventType.RECOMMENDATION_DISMISSED;
                        } else {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    "Action must be SELECTED or DISMISSED.");
                        }

                        try {
                            analyticsService.recordEvent(
                                    tripId,
                                    email,
                                    eventType,
                                    null,
                                    String.valueOf(venueId));

                            Map<String, Object> result = new LinkedHashMap<>();
                            result.put("tripId", tripId);
                            result.put("venueId", venueId);
                            result.put("action", action.toUpperCase());
                            result.put("recorded", true);

                            return ResponseEntity.status(HttpStatus.CREATED)
                                    .body(result);

                        } catch (IllegalArgumentException exception) {
                            throw toHttpException(exception);
                        }
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }

    private ResponseStatusException toHttpException(
            IllegalArgumentException exception) {

        String message = exception.getMessage();

        HttpStatus status = message != null
                && (message.contains("not a member")
                || message.contains("permission"))
                ? HttpStatus.FORBIDDEN
                : HttpStatus.BAD_REQUEST;

        return new ResponseStatusException(status, message);
    }
}