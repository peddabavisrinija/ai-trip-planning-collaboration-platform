package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.TripExpenseShare;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TripExpenseShareRepository extends JpaRepository<TripExpenseShare, Long> {
    List<TripExpenseShare> findByExpense_Trip_Id(Long tripId);
}