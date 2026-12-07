package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ItineraryItemResponse;

public class ItineraryMoveConflictException extends RuntimeException {

    private final ItineraryItemResponse currentState;

    public ItineraryMoveConflictException(
            String message,
            ItineraryItemResponse currentState) {
        super(message);
        this.currentState = currentState;
    }

    public ItineraryItemResponse getCurrentState() {
        return currentState;
    }
}
