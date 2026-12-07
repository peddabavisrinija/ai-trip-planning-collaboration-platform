package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.TripAnalyticsEventRepository;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.LocalDateTime;
import java.util.Set;

@Service
public class TripAnalyticsService {

    private static final Set<EventType> ALLOWED_EVENTS = Set.of(
        EventType.SESSION_STARTED,
        EventType.SESSION_ENDED,
        EventType.PLANNER_JOINED,
        EventType.PLANNER_LEFT,
        EventType.AI_QUESTION,
        EventType.CONFLICT_FLAGGED,
        EventType.CONFLICT_RESOLVED,
        EventType.RECOMMENDATION_VIEWED,
        EventType.RECOMMENDATION_SELECTED,
        EventType.RECOMMENDATION_DISMISSED
    );

    private final TripAnalyticsEventRepository eventRepository;
    private final TripRepository tripRepository;
    private final TripMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final TripAuthorizationService authorizationService;

    public TripAnalyticsService(
            TripAnalyticsEventRepository eventRepository,
            TripRepository tripRepository,
            TripMemberRepository memberRepository,
            UserRepository userRepository,
            TripAuthorizationService authorizationService) {
        this.eventRepository = eventRepository;
        this.tripRepository = tripRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordEvent(
            Long tripId,
            String email,
            EventType eventType,
            String connectionId,
            String referenceId) {

        if (tripId == null || email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                "Trip and authenticated user are required.");
        }

        if (eventType == null || !ALLOWED_EVENTS.contains(eventType)) {
            throw new IllegalArgumentException(
                "Unsupported analytics event.");
        }

        if ((eventType == EventType.PLANNER_JOINED ||
             eventType == EventType.PLANNER_LEFT) &&
            (connectionId == null || connectionId.isBlank() ||
             connectionId.length() > 100)) {
            throw new IllegalArgumentException(
                "A valid connection ID is required for presence events.");
        }

        if (referenceId != null && referenceId.length() > 100) {
            throw new IllegalArgumentException(
                "Reference ID must be 100 characters or fewer.");
        }

        authorizationService.requireMembership(tripId, email);

        Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() ->
                new IllegalArgumentException("Trip not found."));

        User user = userRepository.findByEmail(email)
            .orElseThrow(() ->
                new IllegalArgumentException("User not found."));

        if (eventType == EventType.PLANNER_JOINED ||
            eventType == EventType.PLANNER_LEFT) {

            TripMember member = memberRepository
                .findByTripIdAndUserId(tripId, user.getId())
                .orElseThrow(() ->
                    new IllegalArgumentException("Trip membership not found."));

            TripMember.Role role = member.getRole();

            if (role != TripMember.Role.PLANNER &&
                role != TripMember.Role.LEADER &&
                role != TripMember.Role.ADMIN) {
                throw new IllegalArgumentException(
                    "Only planners and leaders count toward planner presence.");
            }
        }

        eventRepository.save(new TripAnalyticsEvent(
            trip,
            eventType,
            user,
            LocalDateTime.now(),
            connectionId,
            referenceId
        ));
    }
}