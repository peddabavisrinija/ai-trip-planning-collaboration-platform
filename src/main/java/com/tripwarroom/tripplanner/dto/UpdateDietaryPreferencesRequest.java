package com.tripwarroom.tripplanner.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record UpdateDietaryPreferencesRequest(
        @NotNull(message = "dietaryTags is required")
        List<String> dietaryTags
) {}