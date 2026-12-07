package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalTime;

public class ConciergeQuestionRequest {

    @NotBlank(message = "Question is required")
    @Size(max = 1000)
    private String question;

    @DecimalMin("0.01")
    private BigDecimal budgetCeiling;

    @Size(max = 80)
    private String category;

    private LocalTime requestedStartTime;
    private LocalTime requestedEndTime;

    @Min(0)
    @Max(240)
    private Integer bufferMinutes;

    private Double originLat;
    private Double originLng;

    @DecimalMin("0.1")
    @DecimalMax("50.0")
    private Double radiusKm;

    public String getQuestion() { return question; }
    public void setQuestion(String value) { question = value; }

    public BigDecimal getBudgetCeiling() { return budgetCeiling; }
    public void setBudgetCeiling(BigDecimal value) {
        budgetCeiling = value;
    }

    public String getCategory() { return category; }
    public void setCategory(String value) { category = value; }

    public LocalTime getRequestedStartTime() { return requestedStartTime; }
    public void setRequestedStartTime(LocalTime value) {
        requestedStartTime = value;
    }

    public LocalTime getRequestedEndTime() { return requestedEndTime; }
    public void setRequestedEndTime(LocalTime value) {
        requestedEndTime = value;
    }

    public Integer getBufferMinutes() { return bufferMinutes; }
    public void setBufferMinutes(Integer value) { bufferMinutes = value; }

    public Double getOriginLat() { return originLat; }
    public void setOriginLat(Double value) { originLat = value; }

    public Double getOriginLng() { return originLng; }
    public void setOriginLng(Double value) { originLng = value; }

    public Double getRadiusKm() { return radiusKm; }
    public void setRadiusKm(Double value) { radiusKm = value; }
}