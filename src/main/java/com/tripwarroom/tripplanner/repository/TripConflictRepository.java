package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.TripConflict;
import com.tripwarroom.tripplanner.entity.TripConflict.Status;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripConflictRepository
        extends JpaRepository<TripConflict, Long> {

    List<TripConflict> findByTrip_IdAndStatusOrderByDetectedAtAsc(
            Long tripId,
            Status status
    );

    List<TripConflict> findByTrip_IdOrderByDetectedAtAsc(Long tripId);
}
