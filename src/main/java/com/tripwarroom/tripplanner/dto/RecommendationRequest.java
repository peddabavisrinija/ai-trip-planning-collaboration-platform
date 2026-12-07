package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RecommendationRequest {

    @NotNull
    private LocalTime startTime;

    @NotNull
    private LocalTime endTime;

    @DecimalMin("0.01")
    private BigDecimal budgetPerPerson;

    @NotNull
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double anchorLat;

    @NotNull
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double anchorLng;

    @DecimalMin("0.1")
    @DecimalMax("50.0")
    private Double radiusKm = 2.0;

    @Min(0)
    @Max(180)
    private Integer bufferMinutes = 30;

    private List<Set<String>> attendeeDietaryRequirements;

    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    public BigDecimal getBudgetPerPerson() { return budgetPerPerson; }
    public void setBudgetPerPerson(BigDecimal budgetPerPerson) { this.budgetPerPerson = budgetPerPerson; }

    public Double getAnchorLat() { return anchorLat; }
    public void setAnchorLat(Double anchorLat) { this.anchorLat = anchorLat; }

    public Double getAnchorLng() { return anchorLng; }
    public void setAnchorLng(Double anchorLng) { this.anchorLng = anchorLng; }

    public Double getRadiusKm() { return radiusKm; }
    public void setRadiusKm(Double radiusKm) { this.radiusKm = radiusKm; }

    public Integer getBufferMinutes() { return bufferMinutes; }
    public void setBufferMinutes(Integer bufferMinutes) { this.bufferMinutes = bufferMinutes; }

    public List<Set<String>> getAttendeeDietaryRequirements() {
        return attendeeDietaryRequirements;
    }

    public void setAttendeeDietaryRequirements(List<Set<String>> requirements) {
        this.attendeeDietaryRequirements = requirements;
    }
}