package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.TripCategoryBudget;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.repository.TripCategoryBudgetRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class TripCategoryBudgetService {

    private final TripAuthorizationService authorizationService;
    private final TripCategoryBudgetRepository budgetRepository;

    public TripCategoryBudgetService(
            TripAuthorizationService authorizationService,
            TripCategoryBudgetRepository budgetRepository) {
        this.authorizationService = authorizationService;
        this.budgetRepository = budgetRepository;
    }

    @Transactional
    public TripCategoryBudget setBudget(
            Long tripId,
            String userEmail,
            String category,
            BigDecimal budgetCeiling) {

        TripMember member =
                authorizationService.requireMembership(tripId, userEmail);
        authorizationService.requireLeader(member);

        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("Category is required");
        }

        if (category.trim().length() > 80) {
            throw new IllegalArgumentException(
                    "Category must not exceed 80 characters");
        }

        if (budgetCeiling == null
                || budgetCeiling.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Budget ceiling must be greater than zero");
        }

        String normalizedCategory = category.trim();

        TripCategoryBudget budget = budgetRepository
                .findByTripIdAndCategoryIgnoreCase(
                        tripId, normalizedCategory)
                .orElseGet(TripCategoryBudget::new);

        budget.setTrip(member.getTrip());
        budget.setCategory(normalizedCategory);
        budget.setBudgetCeiling(budgetCeiling);

        return budgetRepository.save(budget);
    }
}