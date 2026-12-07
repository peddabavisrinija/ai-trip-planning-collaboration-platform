package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ConciergeAnswerResponse;
import com.tripwarroom.tripplanner.dto.ConciergeQuestionRequest;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.entity.TripCategoryBudget;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.UserDietaryPreference;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.*;

import org.springframework.beans.factory.annotation.Autowired;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.io.IOException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ConciergeService {

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "are", "for", "what", "which", "where",
            "when", "who", "how", "can", "could", "would", "should",
            "is", "was", "were", "with", "from", "that", "this",
            "there", "near", "please", "tell", "about", "show",
            "find", "recommend", "any", "some", "options", "under",
            "below", "less", "than", "in", "at", "to", "me",
            "have", "has", "does", "do", "give", "list"
    );

    private final TripAuthorizationService authorizationService;
    private final VenueRepository venueRepository;
    private final TripAnalyticsService analyticsService;
    private final TripMemberRepository tripMemberRepository;
    private final UserDietaryPreferenceRepository dietaryRepository;
    private final UserRepository userRepository;
    private final TripCategoryBudgetRepository categoryBudgetRepository;
    private final ConciergeAiAnswerGenerator aiAnswerGenerator;
    private final ConciergeKnowledgeService knowledgeService;

    // Compatibility constructor retained for existing unit tests.
    public ConciergeService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository) {
        this(authorizationService, venueRepository, null,
                null, null, null, null, null);
    }

    // Compatibility constructor retained for existing callers.
    public ConciergeService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripAnalyticsService analyticsService) {
        this(authorizationService, venueRepository, analyticsService,
                null, null, null, null, null);
    }

    // Compatibility constructor for existing tests using repositories.
    public ConciergeService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripAnalyticsService analyticsService,
            TripMemberRepository tripMemberRepository,
            UserDietaryPreferenceRepository dietaryRepository,
            UserRepository userRepository,
            TripCategoryBudgetRepository categoryBudgetRepository) {
        this(authorizationService, venueRepository, analyticsService,
                tripMemberRepository, dietaryRepository, userRepository,
                categoryBudgetRepository, null);
    }

    // Compatibility constructor retained for existing tests and callers.
    public ConciergeService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripAnalyticsService analyticsService,
            TripMemberRepository tripMemberRepository,
            UserDietaryPreferenceRepository dietaryRepository,
            UserRepository userRepository,
            TripCategoryBudgetRepository categoryBudgetRepository,
            ConciergeAiAnswerGenerator aiAnswerGenerator) {
        this(authorizationService, venueRepository, analyticsService,
                tripMemberRepository, dietaryRepository, userRepository,
                categoryBudgetRepository, aiAnswerGenerator, null);
    }

    @Autowired
    public ConciergeService(
            TripAuthorizationService authorizationService,
            VenueRepository venueRepository,
            TripAnalyticsService analyticsService,
            TripMemberRepository tripMemberRepository,
            UserDietaryPreferenceRepository dietaryRepository,
            UserRepository userRepository,
            TripCategoryBudgetRepository categoryBudgetRepository,
            ConciergeAiAnswerGenerator aiAnswerGenerator,
            ConciergeKnowledgeService knowledgeService) {

        this.authorizationService = authorizationService;
        this.venueRepository = venueRepository;
        this.analyticsService = analyticsService;
        this.tripMemberRepository = tripMemberRepository;
        this.dietaryRepository = dietaryRepository;
        this.userRepository = userRepository;
        this.categoryBudgetRepository = categoryBudgetRepository;
        this.aiAnswerGenerator = aiAnswerGenerator;
        this.knowledgeService = knowledgeService;
    }
    /*
     * Original question-only API remains backward compatible.
     * Constraint-based recommendations use the request overload below.
     */
    @Transactional
    public ConciergeAnswerResponse ask(
            Long tripId, String userEmail, String question) {

        validateQuestion(question);

        TripMember member =
                authorizationService.requireMembership(tripId, userEmail);

        recordQuestion(tripId, userEmail);

        String destination = member.getTrip().getDestination();
        if (destination == null || destination.isBlank()) {
            return noAnswer();
        }

        List<String> terms = extractTerms(question);
        if (terms.isEmpty()) {
            return noAnswer();
        }

        List<Venue> venues =
                venueRepository.findByDestinationIgnoreCaseAndActiveTrue(
                        destination);

        List<ScoredVenue> matches = venues.stream()
                .map(v -> new ScoredVenue(v,
                        legacyScore(v, terms, question), 0, 0))
                .filter(v -> v.score > 0)
                .sorted(Comparator.comparingInt(
                        (ScoredVenue v) -> v.score).reversed()
                        .thenComparing(v -> safe(v.venue.getName())))
                .limit(5)
                .toList();

        return buildResponse(destination, question, matches);
    }

    @Transactional
    public ConciergeAnswerResponse ask(
            Long tripId, String userEmail,
            ConciergeQuestionRequest request) {

        if (request == null) {
            throw new IllegalArgumentException("Request is required");
        }

        String question = request.getQuestion();
        validateQuestion(question);

        boolean advanced = request.getBudgetCeiling() != null
                || request.getCategory() != null
                || request.getRequestedStartTime() != null
                || request.getRequestedEndTime() != null
                || request.getOriginLat() != null
                || request.getOriginLng() != null
                || request.getRadiusKm() != null
                || request.getBufferMinutes() != null;

        if (!advanced) {
            return ask(tripId, userEmail, question);
        }

        validateAdvancedRequest(request);

        TripMember requester =
                authorizationService.requireMembership(tripId, userEmail);

        recordQuestion(tripId, userEmail);

        String destination = requester.getTrip().getDestination();
        if (destination == null || destination.isBlank()) {
            return noAnswer();
        }

        if (tripMemberRepository == null || dietaryRepository == null
                || userRepository == null
                || categoryBudgetRepository == null) {
            throw new IllegalStateException(
                    "Concierge constraint repositories are not configured");
        }

        User requestingUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        // Combine dietary requirements only from attending trip members.
        // The current data model does not have a separate attendance flag.
        Set<String> requiredDietaryTags = new HashSet<>();

        for (TripMember tripMember :
                tripMemberRepository.findByTripId(tripId)) {

            if (!tripMember.isAttending()) {
                continue;
            }
            if (tripMember.getUser() == null
                    || tripMember.getUser().getId() == null) {
                continue;
            }

            for (UserDietaryPreference preference :
                    dietaryRepository.findByUserId(
                            tripMember.getUser().getId())) {
                if (preference.getDietaryTag() != null) {
                    requiredDietaryTags.add(
                            normalizeTag(preference.getDietaryTag()));
                }
            }
        }

        List<String> terms = extractTerms(question);
        List<Venue> venues =
                venueRepository.findByDestinationIgnoreCaseAndActiveTrue(
                        destination);

        // Destination-specific operational defaults come from authored JSON.
        JsonNode destinationMetadata =
                loadDestinationMetadata(destination);

        JsonNode operationalDefaults =
                destinationMetadata == null
                        ? null
                        : destinationMetadata.path("operationalDefaults");

        double configuredRadius =
                operationalDefaults != null
                        && operationalDefaults.has("radiusKm")
                        ? operationalDefaults.get("radiusKm").asDouble()
                        : 2.0;

        int configuredBuffer =
                operationalDefaults != null
                        && operationalDefaults.has("bufferMinutes")
                        ? operationalDefaults.get("bufferMinutes").asInt()
                        : 30;

        if (!Double.isFinite(configuredRadius)
                || configuredRadius <= 0
                || configuredRadius > 50
                || configuredBuffer < 0
                || configuredBuffer > 240) {
            throw new IllegalStateException(
                    "Invalid destination operational defaults: " + destination);
        }

        double radius = request.getRadiusKm() == null
                ? configuredRadius : request.getRadiusKm();

        int buffer = request.getBufferMinutes() == null
                ? configuredBuffer : request.getBufferMinutes();

        double[] rankingWeights =
                readRankingWeights(destinationMetadata);
        List<ScoredVenue> matches = new ArrayList<>();

        for (Venue venue : venues) {

            if (request.getCategory() != null
                    && !request.getCategory().isBlank()
                    && !safe(venue.getCategory()).equalsIgnoreCase(
                            request.getCategory().trim())) {
                continue;
            }

            // Every required group dietary tag must be supported.
            Set<String> venueTags = venue.getDietaryTags() == null
                    ? Set.of()
                    : venue.getDietaryTags().stream()
                        .filter(Objects::nonNull)
                        .map(this::normalizeTag)
                        .collect(Collectors.toSet());

            if (!venueTags.containsAll(requiredDietaryTags)) {
                continue;
            }

            // Budget precedence:
            // explicit request > requesting user's ceiling >
            // trip category ceiling.
            BigDecimal ceiling = request.getBudgetCeiling();

            if (ceiling == null) {
                ceiling = requestingUser.getBudgetCeiling();
            }

            if (ceiling == null) {
                Optional<TripCategoryBudget> groupBudget =
                        categoryBudgetRepository
                                .findByTripIdAndCategoryIgnoreCase(
                                        tripId, venue.getCategory());

                if (groupBudget.isPresent()) {
                    ceiling = groupBudget.get().getBudgetCeiling();
                }
            }

            // Never imply budget compliance when no ceiling exists.
            if (ceiling == null || venue.getPricePerPerson() == null
                    || venue.getPricePerPerson().compareTo(ceiling) > 0) {
                continue;
            }

            // Opening hours must contain the requested slot plus buffer.
            if (request.getRequestedStartTime() != null) {
                if (!fitsHours(
                        venue.getHoursOpen(),
                        venue.getHoursClose(),
                        request.getRequestedStartTime(),
                        request.getRequestedEndTime(),
                        buffer)) {
                    continue;
                }
            }

            // Exclude venues without valid coordinates. Never guess location.
            if (venue.getLat() == null || venue.getLng() == null
                    || !Double.isFinite(venue.getLat())
                    || !Double.isFinite(venue.getLng())
                    || venue.getLat() < -90 || venue.getLat() > 90
                    || venue.getLng() < -180 || venue.getLng() > 180) {
                continue;
            }

            double distance = calculateDistanceKm(
                    request.getOriginLat(), request.getOriginLng(),
                    venue.getLat(), venue.getLng());

            if (distance > radius) {
                continue;
            }

            int relevance = legacyScore(venue, terms, question);

            // A broad recommendation question may have few matching terms.
            // Retain eligible venues, but relevance does not replace hard filters.
            double score = calculateRecommendationScore(
                    distance, radius, venue.getRating(),
                    venue.getPopularityScore(),
                    venue.getPricePerPerson(), ceiling,
                    rankingWeights[0], rankingWeights[1],
                    rankingWeights[2]);

            matches.add(new ScoredVenue(
                    venue, relevance, score, distance));
        }

        matches.sort(
                Comparator.comparingDouble(
                        (ScoredVenue v) -> v.recommendationScore)
                        .reversed()
                        .thenComparing(v -> safe(v.venue.getName())));

        List<ScoredVenue> top = matches.stream().limit(5).toList();

        return buildResponse(destination, question, top);
    }

    /**
     * Loads authored destination-specific operational metadata.
     * Venue facts remain sourced exclusively from PostgreSQL.
     */
    private JsonNode loadDestinationMetadata(String destination) {

        if (destination == null || destination.isBlank()) {
            throw new IllegalArgumentException(
                    "A destination is required for Concierge metadata lookup");
        }

        String slug = destination.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");

        String resourcePath =
                "destination-metadata/" + slug + ".json";

        try (InputStream input =
                     getClass().getClassLoader()
                             .getResourceAsStream(resourcePath)) {

            if (input == null) {
                throw new IllegalStateException(
                        "No authored metadata is configured for destination '"
                                + destination + "'. Add "
                                + "src/main/resources/destination-metadata/"
                                + slug + ".json before using the Concierge.");
            }

            JsonNode metadata = new ObjectMapper().readTree(input);

            if (metadata == null
                    || !metadata.hasNonNull("destination")
                    || !metadata.get("destination").asText()
                            .equalsIgnoreCase(destination.trim())) {
                throw new IllegalStateException(
                        "Destination metadata identity mismatch: "
                                + resourcePath);
            }

            validateDestinationMetadata(metadata, destination, resourcePath);

            return metadata;

        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not read destination metadata: " + resourcePath,
                    exception);
        }
    }
    /**
     * Reads percentage weights from destination metadata.
     * Defaults preserve the PRD's 40/30/30 ranking.
     */
    /**
     * Validates authored destination configuration before it can influence
     * Concierge defaults, hard constraints, or recommendation ranking.
     */
    private void validateDestinationMetadata(
            JsonNode metadata,
            String destination,
            String resourcePath) {

        if (metadata == null || !metadata.isObject()) {
            throw new IllegalStateException(
                    "Destination metadata must be a JSON object: " + resourcePath);
        }

        if (metadata.path("schemaVersion").asInt(-1) != 1) {
            throw new IllegalStateException(
                    "Unsupported or missing destination metadata schemaVersion: "
                            + resourcePath);
        }

        JsonNode operational = metadata.path("operationalDefaults");
        if (!operational.isObject()
                || !operational.path("radiusKm").isNumber()
                || !operational.path("bufferMinutes").isIntegralNumber()) {
            throw new IllegalStateException(
                    "Destination operationalDefaults must define numeric "
                            + "radiusKm and integer bufferMinutes: " + resourcePath);
        }

        double radius = operational.path("radiusKm").asDouble(Double.NaN);
        int buffer = operational.path("bufferMinutes").asInt(-1);

        if (!Double.isFinite(radius) || radius <= 0 || radius > 50
                || buffer < 0 || buffer > 240) {
            throw new IllegalStateException(
                    "Destination operational defaults are outside supported "
                            + "limits: " + resourcePath);
        }

        JsonNode policy = metadata.path("constraintPolicy");
        String[] requiredPolicies = {
            "requireBudgetCeiling",
            "requireAttendingGroupDietaryCompatibility",
            "requireRequestedSlotWithinVenueHours",
            "requireValidVenueCoordinates",
            "doNotRelaxHardConstraints"
        };

        if (!policy.isObject()) {
            throw new IllegalStateException(
                    "Destination constraintPolicy is required: " + resourcePath);
        }

        for (String key : requiredPolicies) {
            if (!policy.path(key).isBoolean() || !policy.path(key).asBoolean()) {
                throw new IllegalStateException(
                        "Required hard-constraint policy must be true: "
                                + key + " in " + resourcePath);
            }
        }

        JsonNode governance = metadata.path("dataGovernance");
        String[] prohibitedInventedFacts = {
            "inventVenueFacts",
            "inventRatings",
            "inventPrices",
            "inventOpeningHours",
            "inventCoordinates",
            "allowUnsupportedRecommendations"
        };

        if (!governance.isObject()) {
            throw new IllegalStateException(
                    "Destination dataGovernance is required: " + resourcePath);
        }

        for (String key : prohibitedInventedFacts) {
            if (!governance.path(key).isBoolean()
                    || governance.path(key).asBoolean()) {
                throw new IllegalStateException(
                        "Destination data governance must prohibit "
                                + key + ": " + resourcePath);
            }
        }

        if (!governance.path("missingDataPolicy").isTextual()
                || governance.path("missingDataPolicy").asText().isBlank()) {
            throw new IllegalStateException(
                    "Destination missingDataPolicy must be documented: "
                            + resourcePath);
        }

        JsonNode venueSource = metadata.path("venueFactsSource");
        if (!venueSource.isObject()
                || !"postgresql".equalsIgnoreCase(
                        venueSource.path("type").asText())) {
            throw new IllegalStateException(
                    "Venue facts must identify PostgreSQL as the authoritative "
                            + "source: " + resourcePath);
        }

        // Also verifies that all ranking weights exist, are non-negative,
        // and sum to exactly 100.
        readRankingWeights(metadata);
    }
    private double[] readRankingWeights(JsonNode metadata) {

        JsonNode weights = metadata == null
                ? null : metadata.path("rankingWeights");

        if (weights == null || weights.isMissingNode()
                || weights.isNull() || !weights.isObject()) {
            throw new IllegalStateException(
                    "Destination rankingWeights must be explicitly configured");
        }

        if (!weights.has("proximity")
                || !weights.has("quality")
                || !weights.has("budgetHeadroom")) {
            throw new IllegalStateException(
                    "Destination ranking weights are incomplete");
        }

        double proximity = weights.get("proximity").asDouble(Double.NaN);
        double quality = weights.get("quality").asDouble(Double.NaN);
        double budget = weights.get("budgetHeadroom").asDouble(Double.NaN);

        double total = proximity + quality + budget;

        if (!Double.isFinite(proximity)
                || !Double.isFinite(quality)
                || !Double.isFinite(budget)
                || proximity < 0
                || quality < 0
                || budget < 0
                || Math.abs(total - 100.0) > 0.0001) {
            throw new IllegalStateException(
                    "Destination ranking weights must be non-negative "
                            + "and total exactly 100");
        }

        return new double[] {proximity, quality, budget};
    }
    private void validateQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Question is required");
        }
        if (question.length() > 1000) {
            throw new IllegalArgumentException(
                    "Question must not exceed 1000 characters");
        }
    }

    private void validateAdvancedRequest(ConciergeQuestionRequest request) {
        if (request.getOriginLat() == null
                || request.getOriginLng() == null) {
            throw new IllegalArgumentException(
                    "originLat and originLng are required for "
                            + "constraint-based recommendations");
        }

        if (!Double.isFinite(request.getOriginLat())
                || request.getOriginLat() < -90
                || request.getOriginLat() > 90) {
            throw new IllegalArgumentException("Invalid originLat");
        }

        if (!Double.isFinite(request.getOriginLng())
                || request.getOriginLng() < -180
                || request.getOriginLng() > 180) {
            throw new IllegalArgumentException("Invalid originLng");
        }

        if ((request.getRequestedStartTime() == null)
                != (request.getRequestedEndTime() == null)) {
            throw new IllegalArgumentException(
                    "Both requestedStartTime and requestedEndTime "
                            + "must be supplied together");
        }

        if (request.getRequestedStartTime() != null
                && !request.getRequestedEndTime().isAfter(
                        request.getRequestedStartTime())) {
            throw new IllegalArgumentException(
                    "Requested end time must be after start time");
        }

        if (request.getBufferMinutes() != null
                && (request.getBufferMinutes() < 0
                || request.getBufferMinutes() > 240)) {
            throw new IllegalArgumentException(
                    "bufferMinutes must be between 0 and 240");
        }

        if (request.getRadiusKm() != null
                && (!Double.isFinite(request.getRadiusKm())
                || request.getRadiusKm() < 0.1
                || request.getRadiusKm() > 50)) {
            throw new IllegalArgumentException(
                    "radiusKm must be between 0.1 and 50");
        }

        if (request.getBudgetCeiling() != null
                && request.getBudgetCeiling().compareTo(
                        BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Budget ceiling must be greater than zero");
        }
    }

    private void recordQuestion(Long tripId, String email) {
        if (analyticsService != null) {
            analyticsService.recordEvent(
                    tripId, email, EventType.AI_QUESTION, null, null);
        }
    }

    static boolean fitsHours(
            LocalTime opening,
            LocalTime closing,
            LocalTime requestedStart,
            LocalTime requestedEnd,
            int bufferMinutes) {

        if (opening == null || closing == null
                || requestedStart == null || requestedEnd == null) {
            return false;
        }

        int open = opening.getHour() * 60 + opening.getMinute();
        int close = closing.getHour() * 60 + closing.getMinute();
        int start = requestedStart.getHour() * 60
                + requestedStart.getMinute() - bufferMinutes;
        int end = requestedEnd.getHour() * 60
                + requestedEnd.getMinute() + bufferMinutes;

        // Current venue model represents same-day opening hours.
        if (start < 0 || end >= 1440) {
            return false;
        }

        return open <= start && close >= end;
    }

    static double calculateDistanceKm(
            double lat1, double lon1, double lat2, double lon2) {

        double earthRadiusKm = 6371.0088;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);

        return earthRadiusKm * 2
                * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    // Backward-compatible default scoring method.
    static double calculateRecommendationScore(
            double distanceKm,
            double radiusKm,
            BigDecimal rating,
            Integer popularity,
            BigDecimal price,
            BigDecimal budget) {

        return calculateRecommendationScore(
                distanceKm, radiusKm, rating, popularity,
                price, budget, 40.0, 30.0, 30.0);
    }

    // Destination-configurable weighted scoring method.
    static double calculateRecommendationScore(
            double distanceKm,
            double radiusKm,
            BigDecimal rating,
            Integer popularity,
            BigDecimal price,
            BigDecimal budget,
            double proximityWeight,
            double qualityWeight,
            double budgetWeight) {

        if (!Double.isFinite(radiusKm) || radiusKm <= 0) {
            throw new IllegalArgumentException(
                    "Radius must be a positive finite number");
        }

        double totalWeight =
                proximityWeight + qualityWeight + budgetWeight;

        if (!Double.isFinite(proximityWeight)
                || !Double.isFinite(qualityWeight)
                || !Double.isFinite(budgetWeight)
                || proximityWeight < 0
                || qualityWeight < 0
                || budgetWeight < 0
                || Math.abs(totalWeight - 100.0) > 0.0001) {
            throw new IllegalArgumentException(
                    "Scoring weights must be non-negative and total 100");
        }

        double proximityScore = Math.max(
                0, Math.min(100,
                        100 * (1 - distanceKm / radiusKm)));

        double ratingScore = rating == null
                ? Double.NaN
                : Math.max(0, Math.min(100,
                        rating.doubleValue() * 20));

        double popularityScore = popularity == null
                ? Double.NaN
                : Math.max(0, Math.min(100, popularity.doubleValue()));

        double qualityScore;

        if (Double.isNaN(ratingScore)
                && Double.isNaN(popularityScore)) {
            qualityScore = 0;
        } else if (Double.isNaN(ratingScore)) {
            qualityScore = popularityScore;
        } else if (Double.isNaN(popularityScore)) {
            qualityScore = ratingScore;
        } else {
            qualityScore = (ratingScore + popularityScore) / 2;
        }

        double budgetScore = 0;

        if (price != null && budget != null
                && budget.compareTo(BigDecimal.ZERO) > 0) {
            budgetScore = Math.max(0, Math.min(100,
                    budget.subtract(price)
                            .multiply(BigDecimal.valueOf(100))
                            .divide(budget, 4,
                                    java.math.RoundingMode.HALF_UP)
                            .doubleValue()));
        }

        return (proximityWeight / 100.0) * proximityScore
                + (qualityWeight / 100.0) * qualityScore
                + (budgetWeight / 100.0) * budgetScore;
    }
    private List<ConciergeAnswerResponse.DestinationSource>
            buildDestinationSources(String destination) {

        JsonNode metadata = loadDestinationMetadata(destination);
        if (metadata == null) {
            return List.of();
        }

        List<ConciergeAnswerResponse.DestinationSource> sources =
                new ArrayList<>();

        String slug = destination.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");

        sources.add(new ConciergeAnswerResponse.DestinationSource(
                "application_configuration",
                "classpath:destination-metadata/" + slug + ".json",
                "Application-authored operational defaults and constraint "
                        + "policies; not independently verified travel facts."));

        JsonNode venueSource = metadata.path("venueFactsSource");
        if (venueSource.isObject()) {
            sources.add(new ConciergeAnswerResponse.DestinationSource(
                    venueSource.path("type").asText("configured_source"),
                    "active venue catalog",
                    venueSource.path("description").asText(
                            "Venue facts are retrieved from the configured catalog.")));
        }

        return List.copyOf(sources);
    }
    private ConciergeAnswerResponse buildResponse(
            String destination,
            String question,
            List<ScoredVenue> matches) {

        List<ConciergeAnswerResponse.Citation> knowledgeCitations =
                knowledgeService == null
                        ? List.of()
                        : knowledgeService.retrieve(destination, question);

        if (matches.isEmpty() && knowledgeCitations.isEmpty()) {
            return noAnswer();
        }

        List<ConciergeAnswerResponse.Citation> citations =
                new ArrayList<>();
        citations.addAll(knowledgeCitations);

        StringBuilder answer = new StringBuilder();
        if (matches.isEmpty()) {
            answer.append("Based on retrieved knowledge documents for ")
                    .append(destination).append(":");
        } else {
            answer.append("Based on the active ")
                    .append(destination)
                    .append(" venue records:");
        }

        for (ScoredVenue match : matches) {
            Venue v = match.venue;
            answer.append("\n\n").append(v.getName()).append(": ");

            List<String> details = new ArrayList<>();

            if (asksForDietary(question)) {
                details.add(v.getDietaryTags() == null
                        || v.getDietaryTags().isEmpty()
                        ? "dietary information is not recorded"
                        : "dietary tags: "
                            + String.join(", ", v.getDietaryTags()));
            }

            if (asksForPrice(question)) {
                details.add(v.getPricePerPerson() == null
                        ? "price is not recorded"
                        : "price per person: " + v.getPricePerPerson());
            }

            if (asksForHours(question)) {
                details.add(v.getHoursOpen() == null
                        || v.getHoursClose() == null
                        ? "opening hours are not recorded"
                        : "hours: " + v.getHoursOpen()
                                + " to " + v.getHoursClose());
            }

            if (details.isEmpty()) {
                if (v.getCategory() != null) {
                    details.add("category: " + v.getCategory());
                }
                if (v.getPricePerPerson() != null) {
                    details.add("price per person: "
                            + v.getPricePerPerson());
                }
                if (v.getHoursOpen() != null
                        && v.getHoursClose() != null) {
                    details.add("hours: " + v.getHoursOpen()
                            + " to " + v.getHoursClose());
                }
                if (v.getDietaryTags() != null
                        && !v.getDietaryTags().isEmpty()) {
                    details.add("dietary tags: "
                            + String.join(", ", v.getDietaryTags()));
                }
            }

            if (v.getDescription() != null
                    && !v.getDescription().isBlank()) {
                details.add("description: " + v.getDescription());
            }

            if (match.recommendationScore > 0) {
                details.add(String.format(Locale.ROOT,
                        "recommendation score: %.2f/100; distance: %.2f km",
                        match.recommendationScore, match.distanceKm));
            }

            answer.append(String.join("; ", details));

            List<String> sourceFields = new ArrayList<>();
            sourceFields.add("id");
            sourceFields.add("name");
            sourceFields.add("destination");

            if (v.getCategory() != null) sourceFields.add("category");
            if (v.getPricePerPerson() != null)
                sourceFields.add("pricePerPerson");
            if (v.getHoursOpen() != null) sourceFields.add("hoursOpen");
            if (v.getHoursClose() != null) sourceFields.add("hoursClose");
            if (v.getRating() != null) sourceFields.add("rating");
            if (v.getPopularityScore() != null)
                sourceFields.add("popularityScore");
            if (v.getDietaryTags() != null && !v.getDietaryTags().isEmpty())
                sourceFields.add("dietaryTags");
            if (v.getDescription() != null && !v.getDescription().isBlank())
                sourceFields.add("description");

            citations.add(new ConciergeAnswerResponse.Citation(
                    v.getId(), v.getName(), v.getDestination(),
                    v.getCategory(), v.getPricePerPerson(),
                    v.getHoursOpen(), v.getHoursClose(),
                    v.getRating(), v.getPopularityScore(),
                    v.getDietaryTags() == null
                            ? Set.of() : new HashSet<>(v.getDietaryTags()),
                    v.getDescription(), sourceFields,
                    "postgresql",
                    "venue_metadata",
                    "venue_metadata:" + v.getId()));
        }

        if (!knowledgeCitations.isEmpty()) {
            answer.append("\n\nRelevant uploaded document passages:");

            for (ConciergeAnswerResponse.Citation citation
                    : knowledgeCitations) {
                answer.append("\n\n")
                        .append(citation.getVenueName())
                        .append(": ")
                        .append(citation.getDescription())
                        .append(" [")
                        .append(citation.getSourceId())
                        .append("]");
            }
        }

        answer.append("\n\nAll factual details above are drawn from "
                + "retrieved venue metadata or uploaded document passages. "
                + "Missing facts have not been assumed.");

        String finalAnswer = answer.toString();

      if (aiAnswerGenerator != null) {
          finalAnswer = aiAnswerGenerator.generate(question, citations)
                  .orElse(finalAnswer);
      }

      return new ConciergeAnswerResponse(
            true, finalAnswer, citations.size(), citations,
            buildDestinationSources(destination));
    }

    private List<String> extractTerms(String question) {
        return Arrays.stream(question.toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9 ]", " ")
                        .trim().split("\\s+"))
                .map(String::trim)
                .filter(t -> t.length() > 2)
                .filter(t -> !STOP_WORDS.contains(t))
                .map(this::normalize)
                .distinct()
                .toList();
    }

    private String normalize(String term) {
        if (term.endsWith("ies") && term.length() > 4) {
            return term.substring(0, term.length() - 3) + "y";
        }
        if (term.endsWith("s") && term.length() > 4) {
            return term.substring(0, term.length() - 1);
        }
        return term;
    }

    private int legacyScore(
            Venue v, List<String> terms, String question) {

        String name = safe(v.getName()).toLowerCase(Locale.ROOT);
        String category = safe(v.getCategory()).toLowerCase(Locale.ROOT);
        String description =
                safe(v.getDescription()).toLowerCase(Locale.ROOT);
        String tags = v.getDietaryTags() == null ? ""
                : String.join(" ", v.getDietaryTags())
                        .toLowerCase(Locale.ROOT);

        int score = 0;
        for (String term : terms) {
            if (name.contains(term)) score += 4;
            if (category.contains(term)) score += 3;
            if (tags.contains(term)) score += 5;
            if (description.contains(term)) score++;
        }

        if (asksForDietary(question) && !tags.isBlank()) score += 2;
        if (asksForPrice(question) && v.getPricePerPerson() != null) score++;
        if (asksForHours(question)
                && v.getHoursOpen() != null
                && v.getHoursClose() != null) score++;

        return score;
    }

    private boolean asksForDietary(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        return s.contains("diet") || s.contains("vegan")
                || s.contains("vegetarian") || s.contains("halal")
                || s.contains("gluten") || s.contains("food");
    }

    private boolean asksForPrice(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        return s.contains("price") || s.contains("cost")
                || s.contains("budget") || s.contains("cheap")
                || s.contains("expensive");
    }

    private boolean asksForHours(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        return s.contains("hour") || s.contains("open")
                || s.contains("close") || s.contains("time");
    }

    private String normalizeTag(String tag) {
        return tag.trim().toLowerCase(Locale.ROOT);
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private ConciergeAnswerResponse noAnswer() {
        return new ConciergeAnswerResponse(
                false,
                "I could not find supporting information in the active "
                        + "venue records for this trip. No venue details "
                        + "have been assumed or invented.",
                0, List.of());
    }

    private static class ScoredVenue {
        private final Venue venue;
        private final int score;
        private final double recommendationScore;
        private final double distanceKm;

        private ScoredVenue(
                Venue venue, int score,
                double recommendationScore, double distanceKm) {
            this.venue = venue;
            this.score = score;
            this.recommendationScore = recommendationScore;
            this.distanceKm = distanceKm;
        }
    }
}


