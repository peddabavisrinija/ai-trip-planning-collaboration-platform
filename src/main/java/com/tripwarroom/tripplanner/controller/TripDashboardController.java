package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.PastTripResponse;
import com.tripwarroom.tripplanner.dto.CurrentTripResponse;
import com.tripwarroom.tripplanner.service.TripDashboardService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/v1/trips/dashboard")
public class TripDashboardController {

    private final TripDashboardService dashboardService;

    public TripDashboardController(TripDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/past")
    public Mono<ResponseEntity<List<PastTripResponse>>> getPastTrips() {

        return ReactiveSecurityContextHolder.getContext()
                .map(context -> context.getAuthentication().getName())
                .flatMap(email ->
                        Mono.fromCallable(() ->
                                dashboardService.getPastTrips(email))
                                .subscribeOn(Schedulers.boundedElastic())
                                .map(ResponseEntity::ok)
                );
    }

    @GetMapping("/current")
    public Mono<ResponseEntity<List<CurrentTripResponse>>> getCurrentTrips() {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .map(context -> context.getAuthentication().getName())
                .flatMap(email ->
                        Mono.fromCallable(() ->
                                dashboardService.getCurrentTrips(email))
                                .subscribeOn(Schedulers.boundedElastic())
                                .map(ResponseEntity::ok)
                );
    }}