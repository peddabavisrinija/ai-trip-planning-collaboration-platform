
package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.CreateTripRequest;
import com.tripwarroom.tripplanner.dto.TripResponse;
import com.tripwarroom.tripplanner.dto.JoinTripRequest;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.service.TripService;

import jakarta.validation.Valid;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/v1/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    // CREATE A NEW TRIP ROOM
    @PostMapping
    public Mono<ResponseEntity<TripResponse>> createTrip(
            @Valid @RequestBody CreateTripRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {

                    String leaderEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {

                        try {
                            // Check that the end date is after the start date.
                            if (!request.getEndDate()
                                    .isAfter(request.getStartDate())) {

                                throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "End date must be after start date"
                                );
                            }

                            // Create and save the trip.
                            Trip trip = tripService.createTrip(
                                    leaderEmail,
                                    request.getDestination(),
                                    request.getStartDate(),
                                    request.getEndDate(),
                                    request.getTotalBudget(),
                                    request.getMaxParticipants()
                            );

                            // Prepare the API response.
                            TripResponse response = new TripResponse(
                                    trip.getId(),
                                    trip.getInviteCode(),
                                    trip.getStatus().name(),
                                    trip.getLeader().getId(),
                                    trip.getCreatedAt()
                            );

                            return ResponseEntity
                                    .status(HttpStatus.CREATED)
                                    .body(response);

                        } catch (IllegalArgumentException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    exception.getMessage()
                            );
                        }

                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }

    // JOIN AN EXISTING TRIP USING AN INVITE CODE
    @PostMapping("/join")
    public Mono<ResponseEntity<Map<String, Object>>> joinTrip(
            @Valid @RequestBody JoinTripRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {

                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {

                        try {
                            TripMember member = tripService.joinTrip(
                                    userEmail,
                                    request.getInviteCode()
                            );

                            return ResponseEntity.ok(
                                    Map.<String, Object>of(
                                            "message", "Successfully joined the trip",
                                            "tripId", member.getTrip().getId(),
                                            "role", member.getRole().name()
                                    )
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
