
package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.Venue;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VenueRepository extends JpaRepository<Venue, Long> {

    // Find active venues belonging to a destination.
    List<Venue> findByDestinationIgnoreCaseAndActiveTrue(
            String destination
    );

    // Find active venues by destination and category.
    List<Venue> findByDestinationIgnoreCaseAndCategoryIgnoreCaseAndActiveTrue(
            String destination,
            String category
    );

    // Find a venue by ID only if it is active.
    Optional<Venue> findByIdAndActiveTrue(Long id);

    boolean existsByDestinationIgnoreCaseAndNameIgnoreCase(String destination, String name);
}
