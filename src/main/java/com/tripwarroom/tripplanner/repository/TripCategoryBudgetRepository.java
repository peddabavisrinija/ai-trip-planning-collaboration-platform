package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.TripCategoryBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface TripCategoryBudgetRepository
        extends JpaRepository<TripCategoryBudget, Long> {

    Optional<TripCategoryBudget> findByTripIdAndCategoryIgnoreCase(
            Long tripId, String category);
}