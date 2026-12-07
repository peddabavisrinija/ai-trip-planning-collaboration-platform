package com.tripwarroom.tripplanner.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record CurrentTripResponse(
        Long tripId,
        String destination,
        LocalDate startDate,
        LocalDate endDate,
        String tripStatus,
        String memberRole,
        Long leaderUserId,
        String leaderName,
        Integer participantCount,
        Integer maxParticipants,
        boolean roomLocked,
        LocalDateTime joinedAt
) {}