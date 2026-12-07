
package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.NotBlank;

public class JoinTripRequest {

    @NotBlank(message = "Invite code is required")
    private String inviteCode;

    public JoinTripRequest() {
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public void setInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }
}
