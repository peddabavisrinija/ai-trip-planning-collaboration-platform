package com.tripwarroom.tripplanner.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record TripAnalyticsResponse(
    Long tripId,
    String destination,
    LocalDateTime firstSessionStartedAt,
    LocalDateTime lastSessionEndedAt,
    Long totalPlanningDurationSeconds,
    Integer peakConcurrentPlanners,
    Long aiQuestionsAsked,
    Long conflictsFlagged,
    Long conflictsResolved,
    Long recommendationsViewed,
    Long recommendationsSelected,
    Long recommendationsDismissed,
    BigDecimal totalBudget,
    BigDecimal totalSpent,
    BigDecimal remainingBudget,
    List<ParticipantBudget> participantBudgets
) {
    public record ParticipantBudget(
        Long userId,
        String participantName,
        BigDecimal contributedExpenseTotal,
        BigDecimal allocatedExpenseTotal,
        BigDecimal netBalance
    ) {
    }
}