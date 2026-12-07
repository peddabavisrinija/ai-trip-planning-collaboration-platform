package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.ConciergeAnswerResponse;
import com.tripwarroom.tripplanner.dto.ConciergeQuestionRequest;
import com.tripwarroom.tripplanner.service.ConciergeService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/concierge")
public class ConciergeController {

    private final ConciergeService conciergeService;

    public ConciergeController(ConciergeService conciergeService) {
        this.conciergeService = conciergeService;
    }

    @PostMapping("/questions")
    public Mono<ResponseEntity<ConciergeAnswerResponse>> askQuestion(
            @PathVariable Long tripId,
            @Valid @RequestBody ConciergeQuestionRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        try {
                            return ResponseEntity.ok(
                                    conciergeService.ask(
                                            tripId, email, request));
                        } catch (AccessDeniedException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.FORBIDDEN,
                                    exception.getMessage());
                        } catch (IllegalArgumentException exception) {
                            String message = exception.getMessage();

                            HttpStatus status = message != null
                                    && (message.contains("not a member")
                                    || message.contains("User not found"))
                                    ? HttpStatus.FORBIDDEN
                                    : HttpStatus.BAD_REQUEST;

                            throw new ResponseStatusException(
                                    status, message);
                        }
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }
}