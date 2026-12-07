package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TripAnalyticsEventRepository
        extends JpaRepository<TripAnalyticsEvent, Long> {

    List<TripAnalyticsEvent> findByTrip_IdOrderByOccurredAtAsc(Long tripId);

    List<TripAnalyticsEvent> findByTrip_IdAndEventTypeOrderByOccurredAtAsc(
            Long tripId, EventType eventType);

    long countByTrip_IdAndEventType(Long tripId, EventType eventType);

    @Query("""
        SELECT COUNT(e)
        FROM TripAnalyticsEvent e
        WHERE e.trip.id = :tripId
          AND e.eventType = :eventType
          AND e.occurredAt >= :start
          AND e.occurredAt <= :end
        """)
    long countByTripAndTypeBetween(
            @Param("tripId") Long tripId,
            @Param("eventType") EventType eventType,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    // Counts trip-specific recommendation selections and dismissals by venue.
    @Query("""
        SELECT e.referenceId, e.eventType, COUNT(e)
        FROM TripAnalyticsEvent e
        WHERE e.trip.id = :tripId
          AND e.eventType IN :eventTypes
          AND e.referenceId IN :venueIds
        GROUP BY e.referenceId, e.eventType
        """)
    List<Object[]> countRecommendationFeedback(
            @Param("tripId") Long tripId,
            @Param("eventTypes") List<EventType> eventTypes,
            @Param("venueIds") List<String> venueIds);
}