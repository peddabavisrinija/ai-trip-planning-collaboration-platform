
package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public class ItineraryMoveRequest {

    @NotNull(message = "Day index is required")
    @Min(value = 0, message = "Day index cannot be negative")
    private Integer dayIndex;

    @NotNull(message = "Start time is required")
    private LocalTime startTime;

    @NotNull(message = "End time is required")
    private LocalTime endTime;

    @NotNull(message = "Expected position version is required")
    @Min(value = 0, message = "Position version cannot be negative")
    private Integer expectedPositionVersion;

    @Min(value = 0, message = "Position index cannot be negative")
    private Integer positionIndex;

    public ItineraryMoveRequest() {
    }

    public Integer getDayIndex() {
        return dayIndex;
    }

    public void setDayIndex(Integer dayIndex) {
        this.dayIndex = dayIndex;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public Integer getPositionIndex() {
        return positionIndex;
    }

    public void setPositionIndex(Integer positionIndex) {
        this.positionIndex = positionIndex;
    }

    public Integer getExpectedPositionVersion() {
        return expectedPositionVersion;
    }

    public void setExpectedPositionVersion(Integer expectedPositionVersion) {
        this.expectedPositionVersion = expectedPositionVersion;
    }
}
