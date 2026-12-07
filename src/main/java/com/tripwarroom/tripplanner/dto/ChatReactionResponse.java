package com.tripwarroom.tripplanner.dto;

import java.time.LocalDateTime;

public record ChatReactionResponse(
        Long reactionId,
        Long messageId,
        Long tripId,
        String userEmail,
        String emoji,
        LocalDateTime createdAt
) {}