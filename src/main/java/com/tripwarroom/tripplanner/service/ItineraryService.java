
package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ItineraryItemResponse;
import com.tripwarroom.tripplanner.dto.ItineraryMoveRequest;
import com.tripwarroom.tripplanner.entity.ItineraryItem;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.ItineraryItemRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;
import com.tripwarroom.tripplanner.repository.VenueRepository;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class ItineraryService {

    private final ItineraryItemRepository itineraryItemRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final VenueRepository venueRepository;
    private final TripAuthorizationService tripAuthorizationService;
    private final TripRealtimeEventPublisher eventPublisher;
    private final TripAnalyticsService analyticsService;
    private final TripConflictTrackingService conflictTrackingService;

    // Backward-compatible constructor for existing unit tests.
    public ItineraryService(
            ItineraryItemRepository itineraryItemRepository,
            TripRepository tripRepository,
            UserRepository userRepository,
            VenueRepository venueRepository,
            TripAuthorizationService tripAuthorizationService,
            TripRealtimeEventPublisher eventPublisher
    ) {
        this(itineraryItemRepository, tripRepository, userRepository,
                venueRepository, tripAuthorizationService, eventPublisher, null, null);
    }

    public ItineraryService(
            ItineraryItemRepository itineraryItemRepository,
            TripRepository tripRepository,
            UserRepository userRepository,
            VenueRepository venueRepository,
            TripAuthorizationService tripAuthorizationService,
            TripRealtimeEventPublisher eventPublisher,
            TripAnalyticsService analyticsService
    ) {
        this(itineraryItemRepository, tripRepository, userRepository,
                venueRepository, tripAuthorizationService, eventPublisher,
                analyticsService, null);
    }

    @Autowired
    public ItineraryService(
            ItineraryItemRepository itineraryItemRepository,
            TripRepository tripRepository,
            UserRepository userRepository,
            VenueRepository venueRepository,
            TripAuthorizationService tripAuthorizationService,
            TripRealtimeEventPublisher eventPublisher,
            TripAnalyticsService analyticsService,
            TripConflictTrackingService conflictTrackingService
    ) {
        this.itineraryItemRepository = itineraryItemRepository;
        this.tripRepository = tripRepository;
        this.userRepository = userRepository;
        this.venueRepository = venueRepository;
        this.tripAuthorizationService = tripAuthorizationService;
        this.eventPublisher = eventPublisher;
        this.analyticsService = analyticsService;
        this.conflictTrackingService = conflictTrackingService;
    }
// FIX: Keep the Hibernate session open while converting
    // itinerary entities and their lazy-loaded relationships.
    @Transactional(readOnly = true)
    public List<ItineraryItemResponse> getItinerary(
            Long tripId,
            String userEmail
    ) {
        tripAuthorizationService.requireMembership(tripId, userEmail);

        return itineraryItemRepository
                .findByTripIdOrderByDayIndexAscStartTimeAsc(tripId)
                .stream()
                .map(this::convertToResponse)
                .toList();
    }

    @Transactional
    public ItineraryItemResponse addItineraryItem(
            Long tripId,
            String userEmail,
            Long venueId,
            Integer dayIndex,
            LocalTime startTime,
            LocalTime endTime
    ) {
        TripMember member = tripAuthorizationService.requireAnyRole(
                tripId,
                userEmail,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        );

        validateSchedule(dayIndex, startTime, endTime);

        Trip trip = tripRepository.findByIdWithOptimisticBoardLock(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        validateTripDate(trip, dayIndex);

        tripAuthorizationService.requireRoomOpen(trip, member);

        var conflictingItem = itineraryItemRepository
                .findFirstByTrip_IdAndDayIndexAndStartTimeLessThanAndEndTimeGreaterThanOrderByIdAsc(
                        tripId,
                        dayIndex,
                        endTime,
                        startTime
                );

        if (conflictingItem.isPresent()) {
            if (conflictTrackingService != null) {
                conflictTrackingService.flagConflict(
                        tripId,
                        userEmail,
                        null,
                        conflictingItem.get().getId(),
                        dayIndex,
                        startTime,
                        endTime,
                        "ADD"
                );
            } else if (analyticsService != null) {
                analyticsService.recordEvent(
                        tripId, userEmail, EventType.CONFLICT_FLAGGED,
                        null, "schedule_overlap:add"
                );
            }
            eventPublisher.publishNow(
                    tripId,
                    "trip.board.conflict",
                    java.util.Map.of(
                            "action", "add",
                            "dayIndex", dayIndex,
                            "startTime", startTime.toString(),
                            "endTime", endTime.toString(),
                            "reason", "schedule_overlap"
                    )
            );

            throw new IllegalArgumentException(
                    "This activity overlaps with another itinerary item"
            );
        }

        Venue venue = venueRepository.findByIdAndActiveTrue(venueId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Venue not found or inactive"
                        ));

        if (!venue.getDestination().equalsIgnoreCase(
                trip.getDestination())) {
            throw new IllegalArgumentException(
                    "Venue destination must match the trip destination"
            );
        }

        User currentUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Authenticated user not found"
                        ));

        ItineraryItem item = new ItineraryItem();
        item.setTrip(trip);
        item.setVenue(venue);
        item.setPinnedBy(currentUser);
        item.setDayIndex(dayIndex);

        List<ItineraryItem> dayItems = itineraryItemRepository
                .findByTripIdAndDayIndexOrderByPositionIndexAscStartTimeAsc(tripId, dayIndex);

        for (int index = 0; index < dayItems.size(); index++) {
            dayItems.get(index).setPositionIndex(index);
        }

        item.setPositionIndex(dayItems.size());
        item.setStartTime(startTime);
        item.setEndTime(endTime);

        ItineraryItem savedItem = itineraryItemRepository.save(item);
        dayItems.add(savedItem);
        itineraryItemRepository.saveAllAndFlush(dayItems);

        ItineraryItemResponse response = convertToResponse(savedItem);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.board.update",
                java.util.Map.of(
                        "action", "added",
                        "item", response,
                        "reorderedItems", dayItems.stream()
                                .map(this::convertToResponse)
                                .toList()
                )
        );

        return response;
    }

    @Transactional
    public ItineraryItemResponse moveItineraryItem(
            Long tripId,
            Long itemId,
            String userEmail,
            ItineraryMoveRequest request
    ) {
        TripMember member = tripAuthorizationService.requireAnyRole(
                tripId,
                userEmail,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        );

        if (request == null) {
            throw new IllegalArgumentException(
                    "Move request is required"
            );
        }

        validateSchedule(
                request.getDayIndex(),
                request.getStartTime(),
                request.getEndTime()
        );

        if (request.getExpectedPositionVersion() == null
                || request.getExpectedPositionVersion() < 0) {
            throw new IllegalArgumentException(
                    "A valid expected position version is required"
            );
        }

        Trip trip = tripRepository.findByIdWithOptimisticBoardLock(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        validateTripDate(trip, request.getDayIndex());

        tripAuthorizationService.requireRoomOpen(trip, member);

        ItineraryItem item = itineraryItemRepository
                .findByIdAndTripId(itemId, tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Itinerary item not found"
                        ));

        if (item.getLifecycleStage()
                != ItineraryItem.LifecycleStage.DRAFTING) {
            throw new IllegalArgumentException(
                    "Only DRAFTING itinerary items can be moved"
            );
        }

        if (!request.getExpectedPositionVersion()
                .equals(item.getPositionVersion())) {
            throw new ItineraryMoveConflictException(
                    "Itinerary item was changed by another user. Refresh and try again.",
                    convertToResponse(item)
            );
        }

        var conflictingItems = itineraryItemRepository
                .findOverlappingItemsExcluding(
                        tripId,
                        request.getDayIndex(),
                        request.getStartTime(),
                        request.getEndTime(),
                        itemId
                );

        if (!conflictingItems.isEmpty()) {
            if (conflictTrackingService != null) {
                conflictTrackingService.flagConflict(
                        tripId,
                        userEmail,
                        itemId,
                        conflictingItems.get(0).getId(),
                        request.getDayIndex(),
                        request.getStartTime(),
                        request.getEndTime(),
                        "MOVE"
                );
            } else if (analyticsService != null) {
                analyticsService.recordEvent(
                        tripId, userEmail, EventType.CONFLICT_FLAGGED,
                        null, "schedule_overlap:move"
                );
            }
            eventPublisher.publishNow(
                    tripId,
                    "trip.board.conflict",
                    java.util.Map.of(
                            "action", "move",
                            "itemId", itemId,
                            "reason", "schedule_overlap"
                    )
            );
            throw new IllegalArgumentException(
                    "This move overlaps with another itinerary item"
            );
        }

        boolean sameDay = item.getDayIndex().equals(request.getDayIndex());

        List<ItineraryItem> oldDayItems =
                itineraryItemRepository
                        .findByTripIdAndDayIndexOrderByPositionIndexAscStartTimeAsc(
                                tripId, item.getDayIndex());

        oldDayItems.removeIf(existing -> existing.getId().equals(itemId));

        List<ItineraryItem> targetDayItems = sameDay
                ? oldDayItems
                : itineraryItemRepository
                        .findByTripIdAndDayIndexOrderByPositionIndexAscStartTimeAsc(
                                tripId, request.getDayIndex());

        if (!sameDay) {
            targetDayItems.removeIf(existing -> existing.getId().equals(itemId));
        }

        int targetPosition = request.getPositionIndex() != null
                ? request.getPositionIndex()
                : (sameDay
                    ? Math.min(item.getPositionIndex() == null ? 0 : item.getPositionIndex(),
                               targetDayItems.size())
                    : targetDayItems.size());

        if (targetPosition < 0 || targetPosition > targetDayItems.size()) {
            throw new IllegalArgumentException("Position index is outside the target day's ordering range");
        }

        item.setDayIndex(request.getDayIndex());
        item.setStartTime(request.getStartTime());
        item.setEndTime(request.getEndTime());

        targetDayItems.add(targetPosition, item);

        for (int index = 0; index < targetDayItems.size(); index++) {
            targetDayItems.get(index).setPositionIndex(index);
        }

        List<ItineraryItem> affectedItems = new java.util.ArrayList<>();

        if (!sameDay) {
            for (int index = 0; index < oldDayItems.size(); index++) {
                oldDayItems.get(index).setPositionIndex(index);
            }
            affectedItems.addAll(oldDayItems);
        }

        affectedItems.addAll(targetDayItems);
        itineraryItemRepository.saveAllAndFlush(affectedItems);

        ItineraryItemResponse response = convertToResponse(item);

        if (conflictTrackingService != null) {
            conflictTrackingService.resolveClearedConflicts(
                    tripId,
                    userEmail,
                    itemId,
                    request.getDayIndex(),
                    request.getStartTime(),
                    request.getEndTime()
            );
        }

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.board.update",
                java.util.Map.of("action", "moved", "item", response, "reorderedItems", affectedItems.stream().map(this::convertToResponse).toList())
        );

        return response;
    }

    @Transactional
    public ItineraryItemResponse changeLifecycle(
            Long tripId,
            Long itemId,
            String userEmail,
            ItineraryItem.LifecycleStage stage
    ) {
        TripMember member =
                tripAuthorizationService.requireMembership(
                        tripId,
                        userEmail
                );

        tripAuthorizationService.requireLeader(member);

        if (stage == null) {
            throw new IllegalArgumentException(
                    "Lifecycle stage is required"
            );
        }

        ItineraryItem item = itineraryItemRepository
                .findByIdAndTripId(itemId, tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Itinerary item not found"
                        ));

        ItineraryItem.LifecycleStage currentStage =
                item.getLifecycleStage();

        boolean validTransition =
                (currentStage == ItineraryItem.LifecycleStage.DRAFTING
                        && stage == ItineraryItem.LifecycleStage.VOTING)
                || (currentStage == ItineraryItem.LifecycleStage.VOTING
                        && stage == ItineraryItem.LifecycleStage.LOCKED);

        if (!validTransition) {
            throw new IllegalArgumentException(
                    "Invalid lifecycle transition. Allowed transitions are DRAFTING to VOTING and VOTING to LOCKED."
            );
        }

        item.setLifecycleStage(stage);

        ItineraryItem savedItem = itineraryItemRepository.save(item);
        ItineraryItemResponse response = convertToResponse(savedItem);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.board.update",
                java.util.Map.of("action", "lifecycle_changed", "item", response)
        );

        return response;
    }

    @Transactional
    public ItineraryItemResponse overrideLock(
            Long tripId,
            Long itemId,
            String userEmail
    ) {
        TripMember member =
                tripAuthorizationService.requireMembership(
                        tripId,
                        userEmail
                );

        tripAuthorizationService.requireLeader(member);

        ItineraryItem item = itineraryItemRepository
                .findByIdAndTripId(itemId, tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Itinerary item not found"
                        ));

        if (item.getLifecycleStage()
                != ItineraryItem.LifecycleStage.LOCKED) {
            throw new IllegalArgumentException(
                    "Only LOCKED itinerary items can be overridden"
            );
        }

        item.setLifecycleStage(
                ItineraryItem.LifecycleStage.DRAFTING
        );

        ItineraryItem savedItem = itineraryItemRepository.save(item);
        ItineraryItemResponse response = convertToResponse(savedItem);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.board.update",
                java.util.Map.of("action", "lock_overridden", "item", response)
        );

        return response;
    }

    private void validateSchedule(
            Integer dayIndex,
            LocalTime startTime,
            LocalTime endTime
    ) {
        if (dayIndex == null || dayIndex < 0) {
            throw new IllegalArgumentException(
                    "Day index must be zero or greater"
            );
        }

        if (startTime == null || endTime == null
                || !startTime.isBefore(endTime)) {
            throw new IllegalArgumentException(
                    "Start time must be before end time"
            );
        }
    }

    private void validateTripDate(Trip trip, Integer dayIndex) {
        LocalDate activityDate =
                trip.getStartDate().plusDays(dayIndex);

        if (activityDate.isAfter(trip.getEndDate())) {
            throw new IllegalArgumentException(
                    "The selected day is outside the trip date range"
            );
        }
    }

    private ItineraryItemResponse convertToResponse(
            ItineraryItem item
    ) {
        User pinnedBy = item.getPinnedBy();
        Venue venue = item.getVenue();

        return new ItineraryItemResponse(
                item.getId(),
                item.getTrip().getId(),
                venue.getId(),
                venue.getName(),
                venue.getCategory(),
                item.getDayIndex(),
                item.getPositionIndex(),
                item.getStartTime(),
                item.getEndTime(),
                item.getLifecycleStage().name(),
                pinnedBy != null ? pinnedBy.getId() : null,
                pinnedBy != null ? pinnedBy.getFullName() : null,
                item.getPositionVersion()
        );
    }
}

