package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public class OpenVoteRequest {
    @NotEmpty
    private List<@NotNull @Positive Long> venueIds;

    @Positive
    private Integer durationMinutes = 2;

    public List<Long> getVenueIds() { return venueIds; }
    public void setVenueIds(List<Long> venueIds) { this.venueIds = venueIds; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
}
