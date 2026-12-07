package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.TripExpense;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TripExpenseRepository extends JpaRepository<TripExpense, Long> {
    List<TripExpense> findByTrip_IdOrderByCreatedAtDesc(Long tripId);
}