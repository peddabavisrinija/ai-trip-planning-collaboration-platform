package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.repository.TripRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class TripRoomLockService {

    private final TripRepository tripRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;

    public TripRoomLockService(
            TripRepository tripRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher) {
        this.tripRepository = tripRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Map<String, Object> setRoomLocked(
            Long tripId, String leaderEmail, boolean locked) {

        if (tripId == null || leaderEmail == null || leaderEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip ID and Leader details are required");
        }

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        TripMember leader =
                authorizationService.requireMembership(tripId, leaderEmail);

        authorizationService.requireLeader(leader);

        if (trip.getLeader() == null
                || !trip.getLeader().getId().equals(
                        leader.getUser().getId())) {
            throw new IllegalStateException(
                    "Trip Leader record and membership role do not match");
        }

        trip.setRoomLocked(locked);
        tripRepository.saveAndFlush(trip);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.room.lock.updated",
                Map.of(
                        "roomLocked", locked,
                        "changedBy", leaderEmail));

        return Map.of(
                "tripId", tripId,
                "roomLocked", locked,
                "message", locked
                        ? "Trip room locked successfully"
                        : "Trip room unlocked successfully");
    }
}