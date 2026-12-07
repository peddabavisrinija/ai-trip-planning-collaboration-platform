
package com.tripwarroom.tripplanner.dto;

import java.time.LocalTime;

public class ItineraryItemResponse {

    private Long id;
    private Long tripId;
    private Long venueId;
    private String venueName;
    private String category;
    private Integer dayIndex;
    private Integer positionIndex;
    private LocalTime startTime;
    private LocalTime endTime;
    private String lifecycleStage;
    private Long pinnedByUserId;
    private String pinnedByName;
    private Integer positionVersion;

    public ItineraryItemResponse(
            Long id,
            Long tripId,
            Long venueId,
            String venueName,
            String category,
            Integer dayIndex,
            Integer positionIndex,
            LocalTime startTime,
            LocalTime endTime,
            String lifecycleStage,
            Long pinnedByUserId,
            String pinnedByName,
            Integer positionVersion) {

        this.id = id;
        this.tripId = tripId;
        this.venueId = venueId;
        this.venueName = venueName;
        this.category = category;
        this.dayIndex = dayIndex;
        this.positionIndex = positionIndex;
        this.startTime = startTime;
        this.endTime = endTime;
        this.lifecycleStage = lifecycleStage;
        this.pinnedByUserId = pinnedByUserId;
        this.pinnedByName = pinnedByName;
        this.positionVersion = positionVersion;
    }

    public Long getId() {
        return id;
    }

    public Long getTripId() {
        return tripId;
    }

    public Long getVenueId() {
        return venueId;
    }

    public String getVenueName() {
        return venueName;
    }

    public String getCategory() {
        return category;
    }

    public Integer getDayIndex() {
        return dayIndex;
    }

    public Integer getPositionIndex() {
        return positionIndex;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public String getLifecycleStage() {
        return lifecycleStage;
    }

    public Long getPinnedByUserId() {
        return pinnedByUserId;
    }

    public String getPinnedByName() {
        return pinnedByName;
    }

    public Integer getPositionVersion() {
        return positionVersion;
    }
}
