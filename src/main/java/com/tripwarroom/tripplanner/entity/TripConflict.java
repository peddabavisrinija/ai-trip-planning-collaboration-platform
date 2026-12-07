package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(
    name = "trip_conflicts",
    indexes = {
        @Index(name = "idx_trip_conflicts_trip_status",
                columnList = "trip_id,status")
    }
)
public class TripConflict {

    public enum Status {
        OPEN,
        RESOLVED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempted_item_id")
    private ItineraryItem attemptedItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflicting_item_id")
    private ItineraryItem conflictingItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "detected_by_user_id", nullable = false)
    private User detectedBy;

    @Column(name = "action_type", nullable = false, length = 20)
    private String actionType;

    @Column(name = "day_index", nullable = false)
    private Integer dayIndex;

    @Column(name = "proposed_start_time", nullable = false)
    private LocalTime proposedStartTime;

    @Column(name = "proposed_end_time", nullable = false)
    private LocalTime proposedEndTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.OPEN;

    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    protected TripConflict() {
    }

    public TripConflict(
            Trip trip,
            ItineraryItem attemptedItem,
            ItineraryItem conflictingItem,
            User detectedBy,
            String actionType,
            Integer dayIndex,
            LocalTime proposedStartTime,
            LocalTime proposedEndTime) {

        this.trip = trip;
        this.attemptedItem = attemptedItem;
        this.conflictingItem = conflictingItem;
        this.detectedBy = detectedBy;
        this.actionType = actionType;
        this.dayIndex = dayIndex;
        this.proposedStartTime = proposedStartTime;
        this.proposedEndTime = proposedEndTime;
        this.status = Status.OPEN;
        this.detectedAt = LocalDateTime.now();
    }

    public void resolve() {
        if (status == Status.OPEN) {
            status = Status.RESOLVED;
            resolvedAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Trip getTrip() {
        return trip;
    }

    public ItineraryItem getAttemptedItem() {
        return attemptedItem;
    }

    public ItineraryItem getConflictingItem() {
        return conflictingItem;
    }

    public User getDetectedBy() {
        return detectedBy;
    }

    public String getActionType() {
        return actionType;
    }

    public Integer getDayIndex() {
        return dayIndex;
    }

    public LocalTime getProposedStartTime() {
        return proposedStartTime;
    }

    public LocalTime getProposedEndTime() {
        return proposedEndTime;
    }

    public Status getStatus() {
        return status;
    }

    public LocalDateTime getDetectedAt() {
        return detectedAt;
    }

    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }
}