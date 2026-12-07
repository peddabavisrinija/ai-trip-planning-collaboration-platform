package com.tripwarroom.tripplanner.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record TripBudgetResponse(
    Long tripId,
    BigDecimal totalBudget,
    BigDecimal totalSpent,
    BigDecimal remainingBudget,
    boolean overBudget,
    List<ParticipantTotal> participantTotals,
    List<ExpenseSummary> expenses
) {
    public record ParticipantTotal(
        Long userId, String fullName, String email, BigDecimal totalOwed
    ) {}

    public record ExpenseSummary(
        Long expenseId, String description, BigDecimal amount,
        String splitType, String createdBy, LocalDateTime createdAt,
        List<ExpenseShareSummary> shares, String category
    ) {
        public ExpenseSummary(
            Long expenseId, String description, BigDecimal amount,
            String splitType, String createdBy, LocalDateTime createdAt,
            List<ExpenseShareSummary> shares
        ) {
            this(expenseId, description, amount, splitType, createdBy,
                createdAt, shares, null);
        }
    }

    public record ExpenseShareSummary(
        Long userId, String fullName, BigDecimal weight, BigDecimal shareAmount
    ) {}
}