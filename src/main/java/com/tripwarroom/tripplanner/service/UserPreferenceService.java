package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.UserDietaryPreference;
import com.tripwarroom.tripplanner.repository.UserDietaryPreferenceRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
public class UserPreferenceService {

    private final UserRepository userRepository;
    private final UserDietaryPreferenceRepository preferenceRepository;
    private final UserService userService;

    public UserPreferenceService(
            UserRepository userRepository,
            UserDietaryPreferenceRepository preferenceRepository,
            UserService userService) {
        this.userRepository = userRepository;
        this.preferenceRepository = preferenceRepository;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public PreferenceProfile getProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        List<String> tags = preferenceRepository.findByUserId(user.getId())
                .stream()
                .map(UserDietaryPreference::getDietaryTag)
                .sorted()
                .toList();

        return new PreferenceProfile(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getBudgetCeiling(),
                tags
        );
    }

    @Transactional
    public PreferenceProfile updateDietaryPreferences(
            String email, List<String> dietaryTags) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        if (dietaryTags == null) {
            throw new IllegalArgumentException(
                    "dietaryTags is required; use an empty list to clear preferences");
        }

        List<String> normalized = dietaryTags.stream()
                .map(tag -> {
                    if (tag == null || tag.isBlank()) {
                        throw new IllegalArgumentException(
                                "Dietary tags cannot be blank");
                    }
                    String value = tag.trim().toLowerCase(Locale.ROOT);
                    if (value.length() > 50) {
                        throw new IllegalArgumentException(
                                "Dietary tags cannot exceed 50 characters");
                    }
                    return value;
                })
                .distinct()
                .toList();

        preferenceRepository.deleteByUserId(user.getId());

        normalized.forEach(tag ->
                preferenceRepository.save(
                        new UserDietaryPreference(user, tag)));

        return getProfile(email);
    }

    public record PreferenceProfile(
            Long userId,
            String fullName,
            String email,
            BigDecimal budgetCeiling,
            List<String> dietaryTags
    ) {}
}