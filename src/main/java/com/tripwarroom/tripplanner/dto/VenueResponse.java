package com.tripwarroom.tripplanner.dto;

import com.tripwarroom.tripplanner.entity.Venue;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

public class VenueResponse {

    private Long id;
    private String destination;
    private String name;
    private String category;
    private BigDecimal pricePerPerson;
    private LocalTime hoursOpen;
    private LocalTime hoursClose;
    private BigDecimal rating;
    private Integer popularityScore;
    private Double lat;
    private Double lng;
    private String description;
    private Set<String> dietaryTags;

    public VenueResponse() {}

    public VenueResponse(Venue venue) {
        this.id = venue.getId();
        this.destination = venue.getDestination();
        this.name = venue.getName();
        this.category = venue.getCategory();
        this.pricePerPerson = venue.getPricePerPerson();
        this.hoursOpen = venue.getHoursOpen();
        this.hoursClose = venue.getHoursClose();
        this.rating = venue.getRating();
        this.popularityScore = venue.getPopularityScore();
        this.lat = venue.getLat();
        this.lng = venue.getLng();
        this.description = venue.getDescription();
        this.dietaryTags = venue.getDietaryTags() == null
                ? new HashSet<>()
                : new HashSet<>(venue.getDietaryTags());
    }

    public Long getId() { return id; }
    public String getDestination() { return destination; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public BigDecimal getPricePerPerson() { return pricePerPerson; }
    public LocalTime getHoursOpen() { return hoursOpen; }
    public LocalTime getHoursClose() { return hoursClose; }
    public BigDecimal getRating() { return rating; }
    public Integer getPopularityScore() { return popularityScore; }
    public Double getLat() { return lat; }
    public Double getLng() { return lng; }
    public String getDescription() { return description; }
    public Set<String> getDietaryTags() { return dietaryTags; }
}