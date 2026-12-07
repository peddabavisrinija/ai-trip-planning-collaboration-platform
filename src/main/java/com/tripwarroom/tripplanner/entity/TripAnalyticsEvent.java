package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "trip_analytics_events",
    indexes = {
        @Index(name = "idx_analytics_trip_type_time",
                columnList = "trip_id,event_type,occurred_at"),
        @Index(name = "idx_analytics_trip_time",
                columnList = "trip_id,occurred_at")
    }
)
public class TripAnalyticsEvent {

    public enum EventType {
        SESSION_STARTED,
        SESSION_ENDED,
        PLANNER_JOINED,
        PLANNER_LEFT,
        AI_QUESTION,
        CONFLICT_FLAGGED,
        CONFLICT_RESOLVED,
        RECOMMENDATION_VIEWED,
        RECOMMENDATION_SELECTED,
        RECOMMENDATION_DISMISSED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private EventType eventType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "connection_id", length = 100)
    private String connectionId;

    @Column(name = "reference_id", length = 100)
    private String referenceId;

    protected TripAnalyticsEvent() {
    }

    public TripAnalyticsEvent(
            Trip trip,
            EventType eventType,
            User user,
            LocalDateTime occurredAt,
            String connectionId,
            String referenceId) {
        this.trip = trip;
        this.eventType = eventType;
        this.user = user;
        this.occurredAt = occurredAt;
        this.connectionId = connectionId;
        this.referenceId = referenceId;
    }

    @PrePersist
    protected void onCreate() {
        if (occurredAt == null) {
            occurredAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Trip getTrip() {
        return trip;
    }

    public EventType getEventType() {
        return eventType;
    }

    public User getUser() {
        return user;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getConnectionId() {
        return connectionId;
    }

    public String getReferenceId() {
        return referenceId;
    }
}