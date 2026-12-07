package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.UserDietaryPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserDietaryPreferenceRepository
        extends JpaRepository<UserDietaryPreference, Long> {

    List<UserDietaryPreference> findByUserId(Long userId);

    void deleteByUserId(Long userId);
}