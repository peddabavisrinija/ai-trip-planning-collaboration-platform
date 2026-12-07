package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

public class VenueRequest {

    @NotBlank
    private String destination;

    @NotBlank
    private String name;

    @NotBlank
    private String category;

    @NotNull
    @DecimalMin("0.01")
    private BigDecimal pricePerPerson;

    @NotNull
    private LocalTime hoursOpen;

    @NotNull
    private LocalTime hoursClose;

    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("5.0")
    private BigDecimal rating;

    @NotNull
    @Min(0)
    @Max(100)
    private Integer popularityScore;

    @NotNull
    private Double lat;

    @NotNull
    private Double lng;

    @Size(max = 1000)
    private String description;

    private Set<String> dietaryTags = new HashSet<>();

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getPricePerPerson() { return pricePerPerson; }
    public void setPricePerPerson(BigDecimal pricePerPerson) { this.pricePerPerson = pricePerPerson; }
    public LocalTime getHoursOpen() { return hoursOpen; }
    public void setHoursOpen(LocalTime hoursOpen) { this.hoursOpen = hoursOpen; }
    public LocalTime getHoursClose() { return hoursClose; }
    public void setHoursClose(LocalTime hoursClose) { this.hoursClose = hoursClose; }
    public BigDecimal getRating() { return rating; }
    public void setRating(BigDecimal rating) { this.rating = rating; }
    public Integer getPopularityScore() { return popularityScore; }
    public void setPopularityScore(Integer popularityScore) { this.popularityScore = popularityScore; }
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Set<String> getDietaryTags() { return dietaryTags; }
    public void setDietaryTags(Set<String> dietaryTags) { this.dietaryTags = dietaryTags; }
}