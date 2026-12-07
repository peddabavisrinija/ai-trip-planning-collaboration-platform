package com.tripwarroom.tripplanner.dto;

import java.time.LocalDateTime;
import java.time.LocalTime;

public record TripConflictResponse(
        Long id,
        Long attemptedItemId,
        Long conflictingItemId,
        String detectedBy,
        String actionType,
        Integer dayIndex,
        LocalTime proposedStartTime,
        LocalTime proposedEndTime,
        String status,
        LocalDateTime detectedAt,
        LocalDateTime resolvedAt
) {}