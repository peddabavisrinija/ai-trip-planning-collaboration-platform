
package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.ItineraryItemRequest;
import com.tripwarroom.tripplanner.dto.ItineraryItemResponse;
import com.tripwarroom.tripplanner.dto.ItineraryMoveRequest;
import com.tripwarroom.tripplanner.entity.ItineraryItem;
import com.tripwarroom.tripplanner.service.ItineraryService;
import com.tripwarroom.tripplanner.service.ItineraryMoveConflictException;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/itinerary")
public class ItineraryController {

    private final ItineraryService itineraryService;

    public ItineraryController(ItineraryService itineraryService) {
        this.itineraryService = itineraryService;
    }

    // GET all itinerary items for a trip.
    @GetMapping
    public Mono<List<ItineraryItemResponse>> getItinerary(
            @PathVariable Long tripId) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            itineraryService.getItinerary(
                                    tripId,
                                    userEmail
                            )
                    ).subscribeOn(Schedulers.boundedElastic());
                })
                .onErrorMap(IllegalArgumentException.class, exception ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                exception.getMessage()
                        ));
    }

    // POST add a venue to the trip itinerary.
    @PostMapping
    public Mono<ResponseEntity<ItineraryItemResponse>> addItineraryItem(
            @PathVariable Long tripId,
            @Valid @RequestBody ItineraryItemRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            itineraryService.addItineraryItem(
                                    tripId,
                                    userEmail,
                                    request.getVenueId(),
                                    request.getDayIndex(),
                                    request.getStartTime(),
                                    request.getEndTime()
                            )
                    ).subscribeOn(Schedulers.boundedElastic());
                })
                .map(response -> ResponseEntity
                        .status(HttpStatus.CREATED)
                        .body(response))
                .onErrorMap(
                        OptimisticLockingFailureException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "The itinerary board changed concurrently. Refresh and try again."
                        )
                )
                .onErrorMap(
                        IllegalArgumentException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                exception.getMessage()
                        )
                );
    }

    // PATCH move an itinerary item to another day or time.
    @PatchMapping("/{itemId}")
    public Mono<ResponseEntity<ItineraryItemResponse>> moveItineraryItem(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @Valid @RequestBody ItineraryMoveRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            itineraryService.moveItineraryItem(
                                    tripId,
                                    itemId,
                                    userEmail,
                                    request
                            )
                    ).subscribeOn(Schedulers.boundedElastic());
                })
                .map(ResponseEntity::ok)
                .onErrorResume(
                        ItineraryMoveConflictException.class,
                        exception -> Mono.just(
                                ResponseEntity.status(HttpStatus.CONFLICT)
                                        .body(exception.getCurrentState())
                        )
                )
                .onErrorMap(
                        OptimisticLockingFailureException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "The itinerary board changed concurrently. Refresh and try again."
                        )
                )
                .onErrorMap(
                        IllegalArgumentException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                exception.getMessage()
                        )
                );
    }
    // PATCH change the lifecycle stage of an itinerary item.
    @PatchMapping("/{itemId}/lifecycle")
    public Mono<ResponseEntity<ItineraryItemResponse>> changeLifecycle(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @RequestParam ItineraryItem.LifecycleStage stage) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            itineraryService.changeLifecycle(
                                    tripId,
                                    itemId,
                                    userEmail,
                                    stage
                            )
                    ).subscribeOn(Schedulers.boundedElastic());
                })
                .map(ResponseEntity::ok)
                .onErrorMap(
                        OptimisticLockingFailureException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "The itinerary board changed concurrently. Refresh and try again."
                        )
                )
                .onErrorMap(
                        IllegalArgumentException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                exception.getMessage()
                        )
                );
    }

    // POST explicitly override a locked itinerary item.
    @PostMapping("/{itemId}/lock-override")
    public Mono<ResponseEntity<ItineraryItemResponse>> overrideLock(
            @PathVariable Long tripId,
            @PathVariable Long itemId) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> {
                    String userEmail =
                            context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            itineraryService.overrideLock(
                                    tripId,
                                    itemId,
                                    userEmail
                            )
                    ).subscribeOn(Schedulers.boundedElastic());
                })
                .map(ResponseEntity::ok)
                .onErrorMap(
                        OptimisticLockingFailureException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "The itinerary board changed concurrently. Refresh and try again."
                        )
                )
                .onErrorMap(
                        IllegalArgumentException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                exception.getMessage()
                        )
                );
    }
}


