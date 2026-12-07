package com.tripwarroom.tripplanner.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ChatMessageResponse(
        Long id,
        Long tripId,
        String senderName,
        String senderEmail,
        String content,
        LocalDateTime createdAt,
        List<ChatReactionResponse> reactions
) {
}