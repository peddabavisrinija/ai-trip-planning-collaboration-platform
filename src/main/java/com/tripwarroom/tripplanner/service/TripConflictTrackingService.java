package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.*;
import com.tripwarroom.tripplanner.dto.TripConflictResponse;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class TripConflictTrackingService {

    private final TripConflictRepository conflictRepository;
    private final TripRepository tripRepository;
    private final ItineraryItemRepository itineraryRepository;
    private final UserRepository userRepository;
    private final TripAnalyticsEventRepository analyticsRepository;
    private final TripAuthorizationService authorizationService;

    public TripConflictTrackingService(
            TripConflictRepository conflictRepository,
            TripRepository tripRepository,
            ItineraryItemRepository itineraryRepository,
            UserRepository userRepository,
            TripAnalyticsEventRepository analyticsRepository,
            TripAuthorizationService authorizationService) {

        this.conflictRepository = conflictRepository;
        this.tripRepository = tripRepository;
        this.itineraryRepository = itineraryRepository;
        this.userRepository = userRepository;
        this.analyticsRepository = analyticsRepository;
        this.authorizationService = authorizationService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long flagConflict(
            Long tripId,
            String email,
            Long attemptedItemId,
            Long conflictingItemId,
            Integer dayIndex,
            LocalTime startTime,
            LocalTime endTime,
            String actionType) {

        authorizationService.requireMembership(tripId, email);

        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        ItineraryItem attemptedItem = attemptedItemId == null
                ? null
                : itineraryRepository.findByIdAndTripId(
                        attemptedItemId, tripId)
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Attempted itinerary item not found"));

        ItineraryItem conflictingItem =
                itineraryRepository.findByIdAndTripId(
                        conflictingItemId, tripId)
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Conflicting itinerary item not found"));

        TripConflict conflict = conflictRepository.save(
                new TripConflict(
                        trip,
                        attemptedItem,
                        conflictingItem,
                        user,
                        actionType,
                        dayIndex,
                        startTime,
                        endTime
                )
        );

        analyticsRepository.save(new TripAnalyticsEvent(
                trip,
                EventType.CONFLICT_FLAGGED,
                user,
                LocalDateTime.now(),
                null,
                "conflict:" + conflict.getId()
        ));

        return conflict.getId();
    }

        @Transactional
    public void resolveClearedConflicts(
            Long tripId,
            String email,
            Long changedItemId,
            Integer newDayIndex,
            LocalTime newStartTime,
            LocalTime newEndTime) {

        authorizationService.requireMembership(tripId, email);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        List<TripConflict> openConflicts =
                conflictRepository.findByTrip_IdAndStatusOrderByDetectedAtAsc(
                        tripId,
                        TripConflict.Status.OPEN
                );

        for (TripConflict conflict : openConflicts) {

            boolean cleared = false;

            // Case 1: The item that previously caused the conflict
            // has now been moved away from the rejected proposed slot.
            if (conflict.getConflictingItem() != null
                    && conflict.getConflictingItem().getId()
                            .equals(changedItemId)) {

                cleared = !overlaps(
                        newDayIndex,
                        newStartTime,
                        newEndTime,
                        conflict.getDayIndex(),
                        conflict.getProposedStartTime(),
                        conflict.getProposedEndTime()
                );
            }

            // Case 2: The item involved in the rejected move
            // has now been moved to a non-conflicting schedule.
            else if (conflict.getAttemptedItem() != null
                    && conflict.getAttemptedItem().getId()
                            .equals(changedItemId)) {

                ItineraryItem otherItem = conflict.getConflictingItem();

                cleared = otherItem != null && !overlaps(
                        newDayIndex,
                        newStartTime,
                        newEndTime,
                        otherItem.getDayIndex(),
                        otherItem.getStartTime(),
                        otherItem.getEndTime()
                );
            }

            if (cleared) {
                conflict.resolve();
                conflictRepository.save(conflict);

                analyticsRepository.save(new TripAnalyticsEvent(
                        conflict.getTrip(),
                        EventType.CONFLICT_RESOLVED,
                        user,
                        LocalDateTime.now(),
                        null,
                        "conflict:" + conflict.getId()
                ));
            }
        }
    }


    @Transactional(readOnly = true)
    public List<TripConflictResponse> getConflictHistory(
            Long tripId,
            String email) {

        authorizationService.requireMembership(tripId, email);

        return conflictRepository
                .findByTrip_IdOrderByDetectedAtAsc(tripId)
                .stream()
                .map(conflict -> new TripConflictResponse(
                        conflict.getId(),
                        conflict.getAttemptedItem() != null
                                ? conflict.getAttemptedItem().getId() : null,
                        conflict.getConflictingItem() != null
                                ? conflict.getConflictingItem().getId() : null,
                        conflict.getDetectedBy().getFullName(),
                        conflict.getActionType(),
                        conflict.getDayIndex(),
                        conflict.getProposedStartTime(),
                        conflict.getProposedEndTime(),
                        conflict.getStatus().name(),
                        conflict.getDetectedAt(),
                        conflict.getResolvedAt()
                ))
                .toList();
    }
    private boolean overlaps(
            Integer firstDay,
            LocalTime firstStart,
            LocalTime firstEnd,
            Integer secondDay,
            LocalTime secondStart,
            LocalTime secondEnd) {

        return firstDay.equals(secondDay)
                && firstStart.isBefore(secondEnd)
                && firstEnd.isAfter(secondStart);
    }
}