package com.tripwarroom.tripplanner.dto;

import java.math.BigDecimal;
import java.util.List;

public record TripExpenseRequest(
    String description,
    BigDecimal amount,
    String splitType,
    List<ParticipantShareRequest> participants,
    String category
) {
    public TripExpenseRequest(
        String description,
        BigDecimal amount,
        String splitType,
        List<ParticipantShareRequest> participants
    ) {
        this(description, amount, splitType, participants, null);
    }

    public record ParticipantShareRequest(Long userId, BigDecimal weight) {}
}