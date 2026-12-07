package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.RecommendationRequest;
import com.tripwarroom.tripplanner.dto.RecommendationResponse;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.TripCategoryBudget;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.TripCategoryBudgetRepository;
import com.tripwarroom.tripplanner.repository.VenueRepository;
import com.tripwarroom.tripplanner.repository.UserDietaryPreferenceRepository;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.TripAnalyticsEventRepository;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RecommendationService {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private final TripAuthorizationService authorizationService;
    private final VenueRepository venueRepository;
    private final TripCategoryBudgetRepository tripCategoryBudgetRepository;
    private final UserDietaryPreferenceRepository dietaryPreferenceRepository;
    private final TripMemberRepository tripMemberRepository;
    private final TripAnalyticsEventRepository analyticsEventRepository;

    // Compatibility constructor for existing tests.
    public RecommendationService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripCategoryBudgetRepository tripCategoryBudgetRepository) {
        this(authorizationService, venueRepository,
                tripCategoryBudgetRepository, null, null);
    }

    // Compatibility constructor for tests that provide dietary preferences.
    public RecommendationService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripCategoryBudgetRepository tripCategoryBudgetRepository,
            UserDietaryPreferenceRepository dietaryPreferenceRepository) {
        this(authorizationService, venueRepository,
                tripCategoryBudgetRepository, dietaryPreferenceRepository, null);
    }

    // Compatibility constructor for group preference tests.
    public RecommendationService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripCategoryBudgetRepository tripCategoryBudgetRepository,
            UserDietaryPreferenceRepository dietaryPreferenceRepository,
            TripMemberRepository tripMemberRepository) {
        this(authorizationService, venueRepository,
                tripCategoryBudgetRepository, dietaryPreferenceRepository,
                tripMemberRepository, null);
    }

    // Spring injects all repositories, including trip-specific feedback.
    @org.springframework.beans.factory.annotation.Autowired
    public RecommendationService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripCategoryBudgetRepository tripCategoryBudgetRepository,
            UserDietaryPreferenceRepository dietaryPreferenceRepository,
            TripMemberRepository tripMemberRepository,
            TripAnalyticsEventRepository analyticsEventRepository) {
        this.authorizationService = authorizationService;
        this.venueRepository = venueRepository;
        this.tripCategoryBudgetRepository = tripCategoryBudgetRepository;
        this.dietaryPreferenceRepository = dietaryPreferenceRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.analyticsEventRepository = analyticsEventRepository;
    }
    @Transactional(readOnly = true)
    public RecommendationResponse recommend(
            Long tripId,
            String userEmail,
            RecommendationRequest request) {

        TripMember member =
                authorizationService.requireMembership(tripId, userEmail);

        validateRequest(request);

        String destination = member.getTrip().getDestination();

        // In the normal application path, combine saved preferences
        // from every attending member.
        Set<String> requiredTags = new HashSet<>();

        if (tripMemberRepository != null
                && dietaryPreferenceRepository != null) {

            List<TripMember> attendingMembers =
                    tripMemberRepository.findByTripId(tripId);

            for (TripMember attendee : attendingMembers) {
                if (!attendee.isAttending() || attendee.getUser() == null) {
                    continue;
                }

                dietaryPreferenceRepository.findByUserId(
                        attendee.getUser().getId()
                ).forEach(preference -> {
                    if (preference.getDietaryTag() != null
                            && !preference.getDietaryTag().isBlank()) {
                        requiredTags.add(normalize(preference.getDietaryTag()));
                    }
                });
            }

        } else if (request.getAttendeeDietaryRequirements() == null
                && dietaryPreferenceRepository != null
                && member.getUser() != null) {

            // Legacy fallback: use saved preferences only when the
            // request does not explicitly provide dietary requirements.
            dietaryPreferenceRepository.findByUserId(
                    member.getUser().getId()
            ).forEach(preference -> {
                if (preference.getDietaryTag() != null
                        && !preference.getDietaryTag().isBlank()) {
                    requiredTags.add(normalize(preference.getDietaryTag()));
                }
            });
        }
        // Additional caller-supplied requirements can only make filtering stricter.
        List<Set<String>> attendeeRequirements =
                request.getAttendeeDietaryRequirements();

        if (attendeeRequirements != null) {
            for (Set<String> attendeeTags : attendeeRequirements) {
                if (attendeeTags == null) {
                    continue;
                }

                for (String tag : attendeeTags) {
                    if (tag == null || tag.isBlank()) {
                        throw new IllegalArgumentException(
                                "Dietary requirement tags cannot be empty");
                    }
                    requiredTags.add(normalize(tag));
                }
            }
        }
        List<RecommendationResponse.Candidate> candidates =
                new ArrayList<>();

        List<Venue> venues =
                venueRepository.findByDestinationIgnoreCaseAndActiveTrue(
                        destination);

        Map<Long, FeedbackCounts> feedbackByVenue =
                loadGroupFeedback(tripId, venues);

        for (Venue venue : venues) {
            if (venue.getRating() == null
                    || venue.getPopularityScore() == null) {
                continue;
            }

            BigDecimal effectiveBudget =
                    resolveBudget(member, request, venue);

            if (effectiveBudget == null
                    || !passesHardConstraints(
                            venue, request, requiredTags, effectiveBudget)) {
                continue;
            }

            candidates.add(score(venue, request, effectiveBudget, feedbackByVenue.get(venue.getId())));
        }

        candidates.sort(
                Comparator.comparingDouble(
                        RecommendationResponse.Candidate::finalScore)
                        .reversed()
                        .thenComparingDouble(
                                RecommendationResponse.Candidate::distanceKm)
                        .thenComparing(
                                RecommendationResponse.Candidate::pricePerPerson)
        );

        String message = candidates.isEmpty()
                ? "No venues satisfy all requested constraints and an available budget ceiling. No constraints were relaxed."
                : "Recommendations satisfy all supplied hard constraints and the effective budget ceiling.";

        return new RecommendationResponse(
                tripId, destination, message, candidates);
    }

    private BigDecimal resolveBudget(
            TripMember member,
            RecommendationRequest request,
            Venue venue) {

        // 1. An explicit budget in this recommendation request takes priority.
        if (request.getBudgetPerPerson() != null) {
            return request.getBudgetPerPerson();
        }

        // 2. Otherwise use the requesting user's saved personal ceiling.
        if (member.getUser() != null
                && member.getUser().getBudgetCeiling() != null) {
            return member.getUser().getBudgetCeiling();
        }

        // 3. Otherwise use the trip's ceiling for this venue category.
        if (venue.getCategory() == null
                || venue.getCategory().isBlank()
                || member.getTrip().getId() == null) {
            return null;
        }

        return tripCategoryBudgetRepository
                .findByTripIdAndCategoryIgnoreCase(
                        member.getTrip().getId(),
                        venue.getCategory())
                .map(TripCategoryBudget::getBudgetCeiling)
                .orElse(null);
    }

    private void validateRequest(RecommendationRequest request) {

        if (request == null
                || request.getStartTime() == null
                || request.getEndTime() == null
                || request.getAnchorLat() == null
                || request.getAnchorLng() == null) {
            throw new IllegalArgumentException(
                    "Time and anchor coordinates are required");
        }

        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new IllegalArgumentException(
                    "End time must be after start time");
        }

        if (request.getBudgetPerPerson() != null
                && request.getBudgetPerPerson().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Budget per person must be positive");
        }

        if (request.getAnchorLat() < -90 || request.getAnchorLat() > 90
                || request.getAnchorLng() < -180
                || request.getAnchorLng() > 180) {
            throw new IllegalArgumentException(
                    "Anchor coordinates are outside valid ranges");
        }

        if (request.getRadiusKm() == null
                || request.getRadiusKm() <= 0
                || request.getRadiusKm() > 50) {
            throw new IllegalArgumentException(
                    "Radius must be greater than zero and at most 50 km");
        }

        if (request.getBufferMinutes() == null
                || request.getBufferMinutes() < 0
                || request.getBufferMinutes() > 180) {
            throw new IllegalArgumentException(
                    "Buffer must be between 0 and 180 minutes");
        }
    }

    private boolean passesHardConstraints(
            Venue venue,
            RecommendationRequest request,
            Set<String> requiredTags,
            BigDecimal effectiveBudget) {

        if (venue.getPricePerPerson() == null
                || venue.getPricePerPerson().compareTo(effectiveBudget) > 0) {
            return false;
        }

        if (venue.getHoursOpen() == null
                || venue.getHoursClose() == null) {
            return false;
        }

        LocalTime bufferedEnd =
                request.getEndTime().plusMinutes(
                        request.getBufferMinutes());

        if (bufferedEnd.isBefore(request.getEndTime())
                || request.getStartTime().isBefore(venue.getHoursOpen())
                || bufferedEnd.isAfter(venue.getHoursClose())) {
            return false;
        }

        Set<String> availableTags = venue.getDietaryTags() == null
                ? Collections.emptySet()
                : venue.getDietaryTags().stream()
                        .filter(Objects::nonNull)
                        .map(RecommendationService::normalize)
                        .collect(Collectors.toSet());

        if (!availableTags.containsAll(requiredTags)) {
            return false;
        }

        if (venue.getLat() == null || venue.getLng() == null) {
            return false;
        }

        double distance = distanceKm(
                request.getAnchorLat(),
                request.getAnchorLng(),
                venue.getLat(),
                venue.getLng());

        return distance <= request.getRadiusKm();
    }

    private RecommendationResponse.Candidate score(
            Venue venue,
            RecommendationRequest request,
            BigDecimal effectiveBudget,
            FeedbackCounts feedback) {

        double distance = distanceKm(
                request.getAnchorLat(),
                request.getAnchorLng(),
                venue.getLat(),
                venue.getLng());

        double proximityScore = Math.max(
                0.0, 1.0 - distance / request.getRadiusKm());

        double ratingScore =
                venue.getRating().doubleValue() / 5.0;

        double popularityScore =
                venue.getPopularityScore() / 100.0;

        // No feedback preserves the original popularity score.
        // Existing group feedback adjusts popularity using a smoothed
        // selection rate, without changing the overall 40/30/30 weights.
        double collaborativeScore =
                feedback != null && feedback.hasFeedback()
                        ? feedback.selectionRate()
                        : 0.0;

        double adjustedPopularityScore =
                feedback != null && feedback.hasFeedback()
                        ? (popularityScore + collaborativeScore) / 2.0
                        : popularityScore;

        double ratingPopularityScore =
                (ratingScore + adjustedPopularityScore) / 2.0;

        double budgetHeadroomScore =
                effectiveBudget
                        .subtract(venue.getPricePerPerson())
                        .divide(effectiveBudget, 6, RoundingMode.HALF_UP)
                        .doubleValue();

        double finalScore =
                (0.40 * proximityScore)
                + (0.30 * ratingPopularityScore)
                + (0.30 * budgetHeadroomScore);

        return new RecommendationResponse.Candidate(
                venue.getId(),
                venue.getName(),
                venue.getCategory(),
                venue.getPricePerPerson(),
                round(distance),
                venue.getRating().doubleValue(),
                venue.getPopularityScore(),
                round(proximityScore),
                round(ratingPopularityScore),
                round(collaborativeScore),
                round(budgetHeadroomScore),
                round(finalScore),
                venue.getDietaryTags() == null
                        ? Set.of()
                        : Set.copyOf(venue.getDietaryTags()),
                venue.getHoursOpen() + " - " + venue.getHoursClose(),
                venue.getDescription()
        );
    }

    private Map<Long, FeedbackCounts> loadGroupFeedback(
            Long tripId,
            List<Venue> venues) {

        if (analyticsEventRepository == null
                || venues == null
                || venues.isEmpty()) {
            return Collections.emptyMap();
        }

        List<String> venueIds = venues.stream()
                .map(venue -> String.valueOf(venue.getId()))
                .toList();

        List<Object[]> rows =
                analyticsEventRepository.countRecommendationFeedback(
                        tripId,
                        List.of(
                                TripAnalyticsEvent.EventType.RECOMMENDATION_SELECTED,
                                TripAnalyticsEvent.EventType.RECOMMENDATION_DISMISSED
                        ),
                        venueIds);

        Map<Long, FeedbackCounts> result = new HashMap<>();

        for (Object[] row : rows) {
            if (row == null || row.length < 3
                    || row[0] == null || row[1] == null
                    || !(row[2] instanceof Number)) {
                continue;
            }

            Long venueId = Long.valueOf(String.valueOf(row[0]));
            TripAnalyticsEvent.EventType eventType =
                    (TripAnalyticsEvent.EventType) row[1];
            long count = ((Number) row[2]).longValue();

            FeedbackCounts counts = result.computeIfAbsent(
                    venueId, ignored -> new FeedbackCounts());

            if (eventType == TripAnalyticsEvent.EventType.RECOMMENDATION_SELECTED) {
                counts.selected += count;
            } else if (eventType == TripAnalyticsEvent.EventType.RECOMMENDATION_DISMISSED) {
                counts.dismissed += count;
            }
        }

        return result;
    }

    private static final class FeedbackCounts {
        private long selected;
        private long dismissed;

        private boolean hasFeedback() {
            return selected + dismissed > 0;
        }

        private double selectionRate() {
            return (selected + 1.0) / (selected + dismissed + 2.0);
        }
    }
    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private static double distanceKm(
            double lat1, double lon1, double lat2, double lon2) {

        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);

        return EARTH_RADIUS_KM
                * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}