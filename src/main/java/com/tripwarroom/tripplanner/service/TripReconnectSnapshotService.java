package com.tripwarroom.tripplanner.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tripwarroom.tripplanner.dto.ItineraryItemResponse;
import com.tripwarroom.tripplanner.dto.TripBudgetResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class TripReconnectSnapshotService {

    private final ItineraryService itineraryService;
    private final TripBudgetService budgetService;
    private final ObjectMapper objectMapper;

    public TripReconnectSnapshotService(
            ItineraryService itineraryService,
            TripBudgetService budgetService,
            ObjectMapper objectMapper) {
        this.itineraryService = itineraryService;
        this.budgetService = budgetService;
        this.objectMapper = objectMapper;
    }

    public String createSnapshot(Long tripId, String userEmail) {
        List<ItineraryItemResponse> itinerary =
                itineraryService.getItinerary(tripId, userEmail);

        TripBudgetResponse budget =
                budgetService.getBudget(tripId, userEmail);

        Map<String, Object> payload = Map.of(
                "itinerary", itinerary,
                "budget", budget
        );

        Map<String, Object> event = Map.of(
                "event", "trip.state.snapshot",
                "tripId", tripId,
                "payload", payload,
                "ts", System.currentTimeMillis()
        );

        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not serialize reconnect snapshot", exception);
        }
    }
}