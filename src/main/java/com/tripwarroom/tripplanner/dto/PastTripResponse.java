package com.tripwarroom.tripplanner.dto;

import java.time.LocalDate;

public record PastTripResponse(
        Long tripId,
        String destination,
        LocalDate startDate,
        LocalDate endDate,
        String tripStatus,
        String memberRole
) {}