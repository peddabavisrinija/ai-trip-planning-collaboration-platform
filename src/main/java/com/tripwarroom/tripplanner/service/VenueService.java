
package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.VenueRequest;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.VenueRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;

@Service
public class VenueService {

    private final VenueRepository venueRepository;

    public VenueService(VenueRepository venueRepository) {
        this.venueRepository = venueRepository;
    }

    // Validate venue business rules before saving.
    private void validateVenue(VenueRequest request) {

        if (request.getLat() == null
                || request.getLat() < -90
                || request.getLat() > 90) {
            throw new IllegalArgumentException(
                    "Latitude must be between -90 and 90"
            );
        }

        if (request.getLng() == null
                || request.getLng() < -180
                || request.getLng() > 180) {
            throw new IllegalArgumentException(
                    "Longitude must be between -180 and 180"
            );
        }

        if (request.getHoursOpen() == null
                || request.getHoursClose() == null
                || !request.getHoursOpen().isBefore(request.getHoursClose())) {
            throw new IllegalArgumentException(
                    "Opening time must be earlier than closing time"
            );
        }

        if (request.getDietaryTags() != null) {
            for (String tag : request.getDietaryTags()) {
                if (tag == null || tag.isBlank()) {
                    throw new IllegalArgumentException(
                            "Dietary tags cannot be empty"
                    );
                }
            }
        }
    }

    // Convert request data into a venue entity.
    private Venue convertToEntity(VenueRequest request) {

        Venue venue = new Venue();

        venue.setDestination(request.getDestination().trim());
        venue.setName(request.getName().trim());
        venue.setCategory(request.getCategory().trim());
        venue.setPricePerPerson(request.getPricePerPerson());
        venue.setRating(request.getRating());
        venue.setPopularityScore(request.getPopularityScore());
        venue.setHoursOpen(request.getHoursOpen());
        venue.setHoursClose(request.getHoursClose());
        venue.setLat(request.getLat());
        venue.setLng(request.getLng());
        venue.setDescription(request.getDescription());

        venue.setDietaryTags(
                request.getDietaryTags() == null
                        ? new HashSet<>()
                        : new HashSet<>(request.getDietaryTags())
        );

        return venue;
    }

    // Create a new venue. New venues are active by default.
    @Transactional
    public Venue createVenue(VenueRequest request) {

        validateVenue(request);

        Venue venue = convertToEntity(request);

        return venueRepository.save(venue);
    }

    // Retrieve active venues for a destination.
    @Transactional(readOnly = true)
    public List<Venue> getVenuesByDestination(String destination) {

        return venueRepository
                .findByDestinationIgnoreCaseAndActiveTrue(destination);
    }

    // Retrieve active venues by destination and category.
    @Transactional(readOnly = true)
    public List<Venue> getVenuesByDestinationAndCategory(
            String destination,
            String category) {

        return venueRepository
                .findByDestinationIgnoreCaseAndCategoryIgnoreCaseAndActiveTrue(
                        destination,
                        category
                );
    }

    // Retrieve a venue only if it is active.
    @Transactional(readOnly = true)
    public Venue getVenueById(Long id) {

        return venueRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Active venue not found with ID: " + id
                        )
                );
    }

    // Management lookup: includes both active and inactive venues.
    @Transactional(readOnly = true)
    public Venue getVenueByIdForManagement(Long id) {

        return venueRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Venue not found with ID: " + id
                        )
                );
    }

    // Update venue details without changing its active status.
    @Transactional
    public Venue updateVenue(Long id, VenueRequest request) {

        validateVenue(request);

        Venue existingVenue = getVenueByIdForManagement(id);

        existingVenue.setDestination(request.getDestination().trim());
        existingVenue.setName(request.getName().trim());
        existingVenue.setCategory(request.getCategory().trim());
        existingVenue.setPricePerPerson(request.getPricePerPerson());
        existingVenue.setRating(request.getRating());
        existingVenue.setPopularityScore(request.getPopularityScore());
        existingVenue.setHoursOpen(request.getHoursOpen());
        existingVenue.setHoursClose(request.getHoursClose());
        existingVenue.setLat(request.getLat());
        existingVenue.setLng(request.getLng());
        existingVenue.setDescription(request.getDescription());

        existingVenue.setDietaryTags(
                request.getDietaryTags() == null
                        ? new HashSet<>()
                        : new HashSet<>(request.getDietaryTags())
        );

        return venueRepository.save(existingVenue);
    }

    // Deactivate a venue without permanently deleting it.
    @Transactional
    public Venue deactivateVenue(Long id) {

        Venue venue = getVenueByIdForManagement(id);

        if (!venue.isActive()) {
            throw new IllegalArgumentException(
                    "Venue is already inactive"
            );
        }

        venue.setActive(false);

        return venueRepository.save(venue);
    }

    // Reactivate a previously deactivated venue.
    @Transactional
    public Venue activateVenue(Long id) {

        Venue venue = getVenueByIdForManagement(id);

        if (venue.isActive()) {
            throw new IllegalArgumentException(
                    "Venue is already active"
            );
        }

        venue.setActive(true);

        return venueRepository.save(venue);
    }
}
