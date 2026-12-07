package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.entity.TripCategoryBudget;
import com.tripwarroom.tripplanner.service.TripCategoryBudgetService;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/category-budgets")
public class TripCategoryBudgetController {

    private final TripCategoryBudgetService budgetService;

    public TripCategoryBudgetController(
            TripCategoryBudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @PutMapping
    public Mono<Map<String, Object>> setBudget(
            @PathVariable Long tripId,
            @RequestBody Map<String, Object> request) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        try {
                            String category =
                                    (String) request.get("category");

                            Object rawBudget = request.get("budgetCeiling");
                            BigDecimal ceiling = rawBudget == null
                                    ? null
                                    : new BigDecimal(rawBudget.toString());

                            TripCategoryBudget saved =
                                    budgetService.setBudget(
                                            tripId, email, category, ceiling);

                            return Map.<String, Object>of(
                                    "tripId", saved.getTrip().getId(),
                                    "category", saved.getCategory(),
                                    "budgetCeiling", saved.getBudgetCeiling()
                            );
                        } catch (AccessDeniedException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.FORBIDDEN,
                                    exception.getMessage());
                        } catch (IllegalArgumentException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    exception.getMessage());
                        }
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }
}