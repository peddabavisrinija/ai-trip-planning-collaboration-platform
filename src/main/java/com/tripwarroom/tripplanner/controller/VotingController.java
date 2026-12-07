package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.*;
import com.tripwarroom.tripplanner.service.VotingService;
import com.tripwarroom.tripplanner.service.AutomaticVotingService;

import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/itinerary/{itemId}/votes")
public class VotingController {

    private final VotingService votingService;
    private final AutomaticVotingService automaticVotingService;

    public VotingController(
            VotingService votingService,
            AutomaticVotingService automaticVotingService) {

        this.votingService = votingService;
        this.automaticVotingService = automaticVotingService;
    }

    @PostMapping
    public Mono<ResponseEntity<Map<String, Object>>> openVote(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @Valid @RequestBody OpenVoteRequest request) {

        return withUser(email -> votingService.openVote(
                tripId, itemId, email,
                request.getVenueIds(), request.getDurationMinutes()));
    }

    @PostMapping("/{sessionId}/cast")
    public Mono<ResponseEntity<Map<String, Object>>> castVote(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @PathVariable Long sessionId,
            @Valid @RequestBody CastVoteRequest request) {

        return withUser(email -> votingService.castVote(tripId, itemId, sessionId, email, request.getVenueId()));
    }

    @GetMapping("/{sessionId}")
    public Mono<ResponseEntity<Map<String, Object>>> getVote(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @PathVariable Long sessionId) {

        return withUser(email -> votingService.getVote(tripId, itemId, sessionId, email));
    }

    @PostMapping("/{sessionId}/tie-break")
    public Mono<ResponseEntity<Map<String, Object>>> resolveTie(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @PathVariable Long sessionId,
            @Valid @RequestBody ResolveTieRequest request) {

        return withUser(email -> votingService.resolveTie(tripId, itemId, sessionId, email, request.getVenueId()));
    }

    @PostMapping("/propose")
    public Mono<ResponseEntity<Map<String, Object>>> proposeAlternative(
            @PathVariable Long tripId,
            @PathVariable Long itemId,
            @Valid @RequestBody ProposeVenueRequest request) {

        return withUser(email -> automaticVotingService.proposeAlternative(
                tripId, itemId, email, request.getVenueId()));
    }

    private Mono<ResponseEntity<Map<String, Object>>> withUser(
            java.util.function.Function<String, Map<String, Object>> action) {

        return ReactiveSecurityContextHolder.getContext()
                .flatMap(context -> Mono.fromCallable(() ->
                        action.apply(context.getAuthentication().getName()))
                        .subscribeOn(Schedulers.boundedElastic()))
                .map(ResponseEntity::ok)
                .onErrorMap(IllegalArgumentException.class, ex ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, ex.getMessage()));
    }
}