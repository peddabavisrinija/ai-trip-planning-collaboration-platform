package com.tripwarroom.tripplanner.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public class ConciergeAnswerResponse {

    private boolean answered;
    private String answer;
    private int retrievedCount;
    private List<Citation> citations;
    private List<DestinationSource> destinationSources;

    // Backward-compatible constructor.
    public ConciergeAnswerResponse(
            boolean answered,
            String answer,
            int retrievedCount,
            List<Citation> citations) {
        this(answered, answer, retrievedCount, citations, List.of());
    }

    public ConciergeAnswerResponse(
            boolean answered,
            String answer,
            int retrievedCount,
            List<Citation> citations,
            List<DestinationSource> destinationSources) {
        this.answered = answered;
        this.answer = answer;
        this.retrievedCount = retrievedCount;
        this.citations = citations == null ? List.of() : citations;
        this.destinationSources = destinationSources == null
                ? List.of() : destinationSources;
    }

    public boolean isAnswered() { return answered; }
    public String getAnswer() { return answer; }
    public int getRetrievedCount() { return retrievedCount; }
    public List<Citation> getCitations() { return citations; }
    public List<DestinationSource> getDestinationSources() {
        return destinationSources;
    }

    public static class DestinationSource {
        private String sourceType;
        private String sourceLocation;
        private String description;

        public DestinationSource(
                String sourceType,
                String sourceLocation,
                String description) {
            this.sourceType = sourceType;
            this.sourceLocation = sourceLocation;
            this.description = description;
        }

        public String getSourceType() { return sourceType; }
        public String getSourceLocation() { return sourceLocation; }
        public String getDescription() { return description; }
    }

    public static class Citation {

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
        private String sourceType;
        private String sourceLocation;
        private String sourceId;

        public Citation(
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

        public Citation(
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
                List<String> sourceFields,
                String sourceType,
                String sourceLocation,
                String sourceId) {
            this(venueId, venueName, destination, category,
                    pricePerPerson, hoursOpen, hoursClose,
                    rating, popularityScore, dietaryTags,
                    description, sourceFields);
            this.sourceType = sourceType;
            this.sourceLocation = sourceLocation;
            this.sourceId = sourceId;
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
        public String getSourceType() { return sourceType; }
        public String getSourceLocation() { return sourceLocation; }
        public String getSourceId() { return sourceId; }
    }
}