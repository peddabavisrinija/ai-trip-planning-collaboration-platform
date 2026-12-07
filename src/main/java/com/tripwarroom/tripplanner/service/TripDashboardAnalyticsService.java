package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.TripAnalyticsResponse;
import com.tripwarroom.tripplanner.entity.*;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class TripDashboardAnalyticsService {

    private static final BigDecimal ZERO =
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final TripRepository tripRepository;
    private final TripMemberRepository memberRepository;
    private final TripExpenseRepository expenseRepository;
    private final TripExpenseShareRepository shareRepository;
    private final TripAnalyticsEventRepository eventRepository;
    private final TripAuthorizationService authorizationService;

    public TripDashboardAnalyticsService(
            TripRepository tripRepository,
            TripMemberRepository memberRepository,
            TripExpenseRepository expenseRepository,
            TripExpenseShareRepository shareRepository,
            TripAnalyticsEventRepository eventRepository,
            TripAuthorizationService authorizationService) {
        this.tripRepository = tripRepository;
        this.memberRepository = memberRepository;
        this.expenseRepository = expenseRepository;
        this.shareRepository = shareRepository;
        this.eventRepository = eventRepository;
        this.authorizationService = authorizationService;
    }

    @Transactional(readOnly = true)
    public TripAnalyticsResponse getAnalytics(Long tripId, String email) {

        authorizationService.requireMembership(tripId, email);

        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found."));

        List<TripAnalyticsEvent> events =
                eventRepository.findByTrip_IdOrderByOccurredAtAsc(tripId);

        LocalDateTime firstStarted = null;
        LocalDateTime lastEnded = null;
        long totalDurationSeconds = 0L;

        Map<Long, Deque<LocalDateTime>> openSessions = new HashMap<>();
        Map<String, Long> activeConnections = new HashMap<>();
        Set<Long> activePlannerUsers = new HashSet<>();

        int peakConcurrentPlanners = 0;
        long aiQuestions = 0;
        long conflictsFlagged = 0;
        long conflictsResolved = 0;
        long recommendationsViewed = 0;
        long recommendationsSelected = 0;
        long recommendationsDismissed = 0;

        for (TripAnalyticsEvent event : events) {
            EventType type = event.getEventType();
            LocalDateTime time = event.getOccurredAt();

            Long userId = event.getUser() == null
                    ? null : event.getUser().getId();

            if (type == EventType.SESSION_STARTED && userId != null) {
                if (firstStarted == null || time.isBefore(firstStarted)) {
                    firstStarted = time;
                }

                openSessions
                        .computeIfAbsent(userId, key -> new ArrayDeque<>())
                        .addLast(time);
            }

            if (type == EventType.SESSION_ENDED && userId != null) {
                if (lastEnded == null || time.isAfter(lastEnded)) {
                    lastEnded = time;
                }

                Deque<LocalDateTime> starts = openSessions.get(userId);

                if (starts != null && !starts.isEmpty()) {
                    LocalDateTime start = starts.removeFirst();

                    if (!time.isBefore(start)) {
                        totalDurationSeconds +=
                                Duration.between(start, time).getSeconds();
                    }
                }
            }

            if (type == EventType.PLANNER_JOINED
                    && event.getConnectionId() != null
                    && userId != null) {

                activeConnections.put(event.getConnectionId(), userId);

                activePlannerUsers.clear();
                activePlannerUsers.addAll(activeConnections.values());

                peakConcurrentPlanners = Math.max(
                        peakConcurrentPlanners,
                        activePlannerUsers.size());
            }

            if (type == EventType.PLANNER_LEFT
                    && event.getConnectionId() != null) {

                activeConnections.remove(event.getConnectionId());

                activePlannerUsers.clear();
                activePlannerUsers.addAll(activeConnections.values());
            }

            if (type == EventType.AI_QUESTION) {
                aiQuestions++;
            }

            if (type == EventType.CONFLICT_FLAGGED) {
                conflictsFlagged++;
            }

            if (type == EventType.CONFLICT_RESOLVED) {
                conflictsResolved++;
            }

            if (type == EventType.RECOMMENDATION_VIEWED) {
                recommendationsViewed++;
            }

            if (type == EventType.RECOMMENDATION_SELECTED) {
                recommendationsSelected++;
            }

            if (type == EventType.RECOMMENDATION_DISMISSED) {
                recommendationsDismissed++;
            }
        }

        LocalDateTime now = LocalDateTime.now();

        for (Deque<LocalDateTime> starts : openSessions.values()) {
            for (LocalDateTime start : starts) {
                if (!now.isBefore(start)) {
                    totalDurationSeconds +=
                            Duration.between(start, now).getSeconds();
                }
            }
        }

        List<TripExpense> expenses =
                expenseRepository.findByTrip_IdOrderByCreatedAtDesc(tripId);

        BigDecimal totalSpent = expenses.stream()
                .map(TripExpense::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalBudget = trip.getTotalBudget() == null
                ? ZERO
                : trip.getTotalBudget().setScale(2, RoundingMode.HALF_UP);

        BigDecimal remainingBudget = totalBudget.subtract(totalSpent)
                .setScale(2, RoundingMode.HALF_UP);

        Map<Long, BigDecimal> contributedByUser = new HashMap<>();

        for (TripExpense expense : expenses) {
            if (expense.getCreatedBy() != null
                    && expense.getCreatedBy().getId() != null
                    && expense.getAmount() != null) {

                contributedByUser.merge(
                        expense.getCreatedBy().getId(),
                        expense.getAmount(),
                        BigDecimal::add);
            }
        }

        Map<Long, BigDecimal> allocatedByUser = new HashMap<>();

        List<TripExpenseShare> shares =
                shareRepository.findByExpense_Trip_Id(tripId);

        for (TripExpenseShare share : shares) {
            if (share.getUser() != null
                    && share.getUser().getId() != null
                    && share.getShareAmount() != null) {

                allocatedByUser.merge(
                        share.getUser().getId(),
                        share.getShareAmount(),
                        BigDecimal::add);
            }
        }

        List<TripAnalyticsResponse.ParticipantBudget> participantBudgets =
                memberRepository.findByTripId(tripId).stream()
                        .map(member -> {
                            User user = member.getUser();
                            Long userId = user.getId();

                            BigDecimal contributed =
                                    contributedByUser.getOrDefault(
                                            userId, BigDecimal.ZERO)
                                            .setScale(2, RoundingMode.HALF_UP);

                            BigDecimal allocated =
                                    allocatedByUser.getOrDefault(
                                            userId, BigDecimal.ZERO)
                                            .setScale(2, RoundingMode.HALF_UP);

                            BigDecimal netBalance = contributed
                                    .subtract(allocated)
                                    .setScale(2, RoundingMode.HALF_UP);

                            return new TripAnalyticsResponse.ParticipantBudget(
                                    userId,
                                    user.getFullName(),
                                    contributed,
                                    allocated,
                                    netBalance);
                        })
                        .toList();

        return new TripAnalyticsResponse(
                trip.getId(),
                trip.getDestination(),
                firstStarted,
                lastEnded,
                totalDurationSeconds,
                peakConcurrentPlanners,
                aiQuestions,
                conflictsFlagged,
                conflictsResolved,
                recommendationsViewed,
                recommendationsSelected,
                recommendationsDismissed,
                totalBudget,
                totalSpent,
                remainingBudget,
                participantBudgets);
    }
}