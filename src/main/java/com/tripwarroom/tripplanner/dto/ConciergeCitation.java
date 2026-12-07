package com.tripwarroom.tripplanner.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public class ConciergeCitation {

    private Long venueId;
    private String venueName;
    private String destination;
    private String category;
    private BigDecimal pricePerPerson;
    private LocalTime hoursOpen;
    private LocalTime hoursClose;
    private BigDecimal rating;
    private Integer popularityScore;
    private Set<String> dietaryTags;
    private String description;
    private List<String> sourceFields;

    public ConciergeCitation(
            Long venueId,
            String venueName,
            String destination,
            String category,
            BigDecimal pricePerPerson,
            LocalTime hoursOpen,
            LocalTime hoursClose,
            BigDecimal rating,
            Integer popularityScore,
            Set<String> dietaryTags,
            String description,
            List<String> sourceFields) {

        this.venueId = venueId;
        this.venueName = venueName;
        this.destination = destination;
        this.category = category;
        this.pricePerPerson = pricePerPerson;
        this.hoursOpen = hoursOpen;
        this.hoursClose = hoursClose;
        this.rating = rating;
        this.popularityScore = popularityScore;
        this.dietaryTags = dietaryTags;
        this.description = description;
        this.sourceFields = sourceFields;
    }

    public Long getVenueId() { return venueId; }
    public String getVenueName() { return venueName; }
    public String getDestination() { return destination; }
    public String getCategory() { return category; }
    public BigDecimal getPricePerPerson() { return pricePerPerson; }
    public LocalTime getHoursOpen() { return hoursOpen; }
    public LocalTime getHoursClose() { return hoursClose; }
    public BigDecimal getRating() { return rating; }
    public Integer getPopularityScore() { return popularityScore; }
    public Set<String> getDietaryTags() { return dietaryTags; }
    public String getDescription() { return description; }
    public List<String> getSourceFields() { return sourceFields; }
}