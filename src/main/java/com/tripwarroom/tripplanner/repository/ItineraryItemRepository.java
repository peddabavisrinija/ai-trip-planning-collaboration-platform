
package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.ItineraryItem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface ItineraryItemRepository
        extends JpaRepository<ItineraryItem, Long> {

    @Query("SELECT item FROM ItineraryItem item WHERE item.trip.id = :tripId ORDER BY item.dayIndex ASC, item.positionIndex ASC, item.startTime ASC")
    List<ItineraryItem> findByTripIdOrderByDayIndexAscStartTimeAsc(
            Long tripId
    );

    List<ItineraryItem> findByTripIdAndDayIndexOrderByPositionIndexAscStartTimeAsc(
            Long tripId, Integer dayIndex
    );

    Optional<ItineraryItem> findByIdAndTripId(
            Long itemId,
            Long tripId
    );

    boolean existsByIdAndTripId(
            Long itemId,
            Long tripId
    );

    // Check whether a new itinerary item overlaps an existing item.
    boolean existsByTrip_IdAndDayIndexAndStartTimeLessThanAndEndTimeGreaterThan(
            Long tripId,
            Integer dayIndex,
            LocalTime newEndTime,
            LocalTime newStartTime
    );

    // Check overlaps while excluding the item currently being moved.
    @Query("""
            SELECT CASE WHEN COUNT(item) > 0
                THEN TRUE ELSE FALSE END
            FROM ItineraryItem item
            WHERE item.trip.id = :tripId
              AND item.dayIndex = :dayIndex
              AND item.startTime < :newEndTime
              AND item.endTime > :newStartTime
              AND item.id <> :excludedItemId
            """)
    boolean existsOverlappingItemExcluding(
            @Param("tripId") Long tripId,
            @Param("dayIndex") Integer dayIndex,
            @Param("newStartTime") LocalTime newStartTime,
            @Param("newEndTime") LocalTime newEndTime,
            @Param("excludedItemId") Long excludedItemId
    );

    // Return the first item overlapping a proposed new schedule.
    Optional<ItineraryItem> findFirstByTrip_IdAndDayIndexAndStartTimeLessThanAndEndTimeGreaterThanOrderByIdAsc(
            Long tripId,
            Integer dayIndex,
            LocalTime newEndTime,
            LocalTime newStartTime
    );

    // Return the first overlapping item, excluding the item being moved.
    @Query("""
            SELECT item
            FROM ItineraryItem item
            WHERE item.trip.id = :tripId
              AND item.dayIndex = :dayIndex
              AND item.startTime < :newEndTime
              AND item.endTime > :newStartTime
              AND item.id <> :excludedItemId
            ORDER BY item.id ASC
            """)
    List<ItineraryItem> findOverlappingItemsExcluding(
            @Param("tripId") Long tripId,
            @Param("dayIndex") Integer dayIndex,
            @Param("newStartTime") LocalTime newStartTime,
            @Param("newEndTime") LocalTime newEndTime,
            @Param("excludedItemId") Long excludedItemId
    );
    // Atomically move an item only when its version and lifecycle match.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ItineraryItem item
            SET item.dayIndex = :dayIndex,
                item.startTime = :startTime,
                item.endTime = :endTime,
                item.positionVersion = item.positionVersion + 1
            WHERE item.id = :itemId
              AND item.trip.id = :tripId
              AND item.positionVersion = :expectedVersion
              AND item.lifecycleStage = :draftingStage
            """)
    int moveIfVersionMatches(
            @Param("itemId") Long itemId,
            @Param("tripId") Long tripId,
            @Param("dayIndex") Integer dayIndex,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("expectedVersion") Integer expectedVersion,
            @Param("draftingStage") ItineraryItem.LifecycleStage draftingStage
    );
}
