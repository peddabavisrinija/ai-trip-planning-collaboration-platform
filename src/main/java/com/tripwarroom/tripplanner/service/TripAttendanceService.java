package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.TripMember;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class TripAttendanceService {

    private final TripAuthorizationService authorizationService;

    public TripAttendanceService(
            TripAuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @Transactional
    public Map<String, Object> updateMyAttendance(
            Long tripId, String userEmail, boolean attending) {

        if (tripId == null || tripId <= 0) {
            throw new IllegalArgumentException("Invalid trip ID");
        }

        TripMember member =
                authorizationService.requireMembership(tripId, userEmail);

        member.setAttending(attending);

        return Map.of(
                "tripId", tripId,
                "attending", member.isAttending(),
                "message", attending
                        ? "You are marked as attending"
                        : "You are marked as not attending"
        );
    }
}
