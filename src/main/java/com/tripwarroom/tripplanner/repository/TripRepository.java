package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.Trip;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    Optional<Trip> findByInviteCode(String inviteCode);

    boolean existsByInviteCode(String inviteCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.inviteCode = :inviteCode")
    Optional<Trip> findByInviteCodeForUpdate(
            @Param("inviteCode") String inviteCode
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :tripId")
    Optional<Trip> findByIdForUpdate(
            @Param("tripId") Long tripId
    );

    // Uses optimistic version checking, not a pessimistic database row lock.
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("SELECT t FROM Trip t WHERE t.id = :tripId")
    Optional<Trip> findByIdWithOptimisticBoardLock(
            @Param("tripId") Long tripId
    );
}
