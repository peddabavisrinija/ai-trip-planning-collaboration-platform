package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.TripBudgetResponse;
import com.tripwarroom.tripplanner.dto.TripExpenseRequest;
import com.tripwarroom.tripplanner.service.TripBudgetService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/budget")
public class TripBudgetController {
    private final TripBudgetService budgetService;

    public TripBudgetController(TripBudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public Mono<ResponseEntity<TripBudgetResponse>> getBudget(@PathVariable Long tripId) {
        return currentEmail().flatMap(email ->
            Mono.fromCallable(() -> budgetService.getBudget(tripId, email))
                .subscribeOn(Schedulers.boundedElastic())
                .map(ResponseEntity::ok)
        ).onErrorResume(IllegalArgumentException.class, error ->
            Mono.just(ResponseEntity.badRequest().build()));
    }

    @PostMapping("/expenses")
    public Mono<ResponseEntity<TripBudgetResponse>> addExpense(
        @PathVariable Long tripId,
        @RequestBody TripExpenseRequest request
    ) {
        return currentEmail().flatMap(email ->
            Mono.fromCallable(() -> budgetService.addExpense(tripId, email, request))
                .subscribeOn(Schedulers.boundedElastic())
                .map(result -> ResponseEntity.status(HttpStatus.CREATED).body(result))
        ).onErrorResume(IllegalArgumentException.class, error ->
            Mono.just(ResponseEntity.badRequest().build()));
    }

    private Mono<String> currentEmail() {
        return ReactiveSecurityContextHolder.getContext()
            .map(SecurityContext::getAuthentication)
            .map(authentication -> authentication.getName());
    }
}