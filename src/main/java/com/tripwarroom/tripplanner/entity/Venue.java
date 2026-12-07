package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "venue_metadata")
public class Venue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String destination;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    @Column(name = "price_per_person", nullable = false, precision = 12, scale = 2)
    private BigDecimal pricePerPerson;

    @Column(name = "hours_open", nullable = false)
    private LocalTime hoursOpen;

    @Column(name = "hours_close", nullable = false)
    private LocalTime hoursClose;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    @Column(length = 1000)
    private String description;

    @Column(name = "rating", precision = 2, scale = 1)
    private BigDecimal rating;

    @Column(name = "popularity_score")
    private Integer popularityScore;

    @Column(nullable = false)
    private boolean active = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "venue_dietary_tags", joinColumns = @JoinColumn(name = "venue_id"))
    @Column(name = "tag")
    private Set<String> dietaryTags = new HashSet<>();

    public Venue() {}

    public Long getId() { return id; }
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
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getRating() { return rating; }
    public void setRating(BigDecimal rating) { this.rating = rating; }
    public Integer getPopularityScore() { return popularityScore; }
    public void setPopularityScore(Integer popularityScore) { this.popularityScore = popularityScore; }
    public Set<String> getDietaryTags() { return dietaryTags; }
    public void setDietaryTags(Set<String> dietaryTags) { this.dietaryTags = dietaryTags; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}