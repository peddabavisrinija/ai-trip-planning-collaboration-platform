package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.repository.TripRepository;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class TripLifecycleService {

    private final TripRepository tripRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;

    public TripLifecycleService(
            TripRepository tripRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher) {

        this.tripRepository = tripRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Trip changeStatus(
            Long tripId,
            String userEmail,
            Trip.Status targetStatus) {

        if (tripId == null || userEmail == null || userEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip ID and authenticated user are required"
            );
        }

        if (targetStatus == null) {
            throw new IllegalArgumentException(
                    "Target trip status is required"
            );
        }

        TripMember member = authorizationService.requireMembership(
                tripId,
                userEmail
        );

        authorizationService.requireLeader(member);

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Trip not found"));

        Trip.Status previousStatus = trip.getStatus();

        boolean validTransition =
                (previousStatus == Trip.Status.DRAFTING
                        && targetStatus == Trip.Status.LIVE)
                ||
                (previousStatus == Trip.Status.LIVE
                        && targetStatus == Trip.Status.FINALIZED);

        if (!validTransition) {
            throw new IllegalArgumentException(
                    "Invalid trip status transition from "
                            + previousStatus + " to " + targetStatus
            );
        }

        trip.setStatus(targetStatus);

        Trip savedTrip = tripRepository.save(trip);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.status.update",
                Map.of(
                        "previousStatus", previousStatus.name(),
                        "status", targetStatus.name(),
                        "changedBy", userEmail
                )
        );

        return savedTrip;
    }
}