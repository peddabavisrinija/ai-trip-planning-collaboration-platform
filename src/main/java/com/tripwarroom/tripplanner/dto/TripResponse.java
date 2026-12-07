
package com.tripwarroom.tripplanner.dto;

import java.time.LocalDateTime;

public class TripResponse {

    private Long tripId;
    private String inviteCode;
    private String status;
    private Long leaderUserId;
    private LocalDateTime createdAt;

    public TripResponse(
            Long tripId,
            String inviteCode,
            String status,
            Long leaderUserId,
            LocalDateTime createdAt) {

        this.tripId = tripId;
        this.inviteCode = inviteCode;
        this.status = status;
        this.leaderUserId = leaderUserId;
        this.createdAt = createdAt;
    }

    public Long getTripId() {
        return tripId;
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public String getStatus() {
        return status;
    }

    public Long getLeaderUserId() {
        return leaderUserId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
