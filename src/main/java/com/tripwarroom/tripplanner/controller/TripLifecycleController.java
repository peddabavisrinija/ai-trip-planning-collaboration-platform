package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.service.TripLifecycleService;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips")
public class TripLifecycleController {

    private final TripLifecycleService lifecycleService;

    public TripLifecycleController(
            TripLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @PatchMapping("/{tripId}/status/live")
    public Mono<ResponseEntity<Map<String, Object>>> startTrip(
            @PathVariable Long tripId) {

        return changeStatus(tripId, Trip.Status.LIVE);
    }

    @PatchMapping("/{tripId}/status/finalize")
    public Mono<ResponseEntity<Map<String, Object>>> finalizeTrip(
            @PathVariable Long tripId) {

        return changeStatus(tripId, Trip.Status.FINALIZED);
    }

    private Mono<ResponseEntity<Map<String, Object>>> changeStatus(
            Long tripId,
            Trip.Status targetStatus) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {

                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {

                        try {
                            Trip trip = lifecycleService.changeStatus(
                                    tripId,
                                    userEmail,
                                    targetStatus
                            );

                            return ResponseEntity.ok(
                                    Map.<String, Object>of(
                                            "message",
                                            "Trip status updated successfully",
                                            "tripId",
                                            trip.getId(),
                                            "status",
                                            trip.getStatus().name()
                                    )
                            );

                        } catch (EntityNotFoundException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    exception.getMessage()
                            );

                        } catch (AccessDeniedException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.FORBIDDEN,
                                    exception.getMessage()
                            );

                        } catch (IllegalArgumentException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    exception.getMessage()
                            );
                        }

                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }
}