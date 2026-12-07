package com.tripwarroom.tripplanner.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

public class RecommendationResponse {

    private Long tripId;
    private String destination;
    private String message;
    private List<Candidate> recommendations;

    public RecommendationResponse(
            Long tripId,
            String destination,
            String message,
            List<Candidate> recommendations) {
        this.tripId = tripId;
        this.destination = destination;
        this.message = message;
        this.recommendations = recommendations;
    }

    public Long getTripId() { return tripId; }
    public String getDestination() { return destination; }
    public String getMessage() { return message; }
    public List<Candidate> getRecommendations() { return recommendations; }

    public record Candidate(
            Long venueId,
            String name,
            String category,
            BigDecimal pricePerPerson,
            double distanceKm,
            double rating,
            int popularityScore,
            double proximityScore,
            double ratingPopularityScore,
            double collaborativeScore,
           double budgetHeadroomScore,
            double finalScore,
            Set<String> dietaryTags,
            String openingHours,
            String description
    ) {}
}