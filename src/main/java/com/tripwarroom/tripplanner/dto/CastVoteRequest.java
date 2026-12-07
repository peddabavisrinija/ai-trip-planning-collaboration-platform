package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CastVoteRequest {
    @NotNull
    @Positive
    private Long venueId;

    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }
}
