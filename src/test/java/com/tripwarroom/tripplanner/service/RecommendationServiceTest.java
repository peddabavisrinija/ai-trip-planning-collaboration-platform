package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.RecommendationRequest;
import com.tripwarroom.tripplanner.dto.RecommendationResponse;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.UserDietaryPreference;
import com.tripwarroom.tripplanner.entity.TripCategoryBudget;
import com.tripwarroom.tripplanner.repository.TripCategoryBudgetRepository;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.VenueRepository;
import com.tripwarroom.tripplanner.repository.UserDietaryPreferenceRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecommendationServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final String EMAIL = "planner@example.com";

    @Mock
    private TripAuthorizationService authorizationService;

    @Mock
    private VenueRepository venueRepository;
    @Mock
    private TripCategoryBudgetRepository tripCategoryBudgetRepository;

    @Mock
    private UserDietaryPreferenceRepository dietaryPreferenceRepository;

    @Mock
    private User user;

    @Mock
    private TripCategoryBudget groupBudget;

    @Mock
    private TripMember member;

    @Mock
    private Trip trip;

    private RecommendationService service;

    @BeforeEach
    void setUp() {
        service = new RecommendationService(
                authorizationService,
                venueRepository,
                tripCategoryBudgetRepository,
                dietaryPreferenceRepository
        );

        when(user.getId()).thenReturn(99L);
        when(dietaryPreferenceRepository.findByUserId(99L))
                .thenReturn(List.of());

        when(authorizationService.requireMembership(TRIP_ID, EMAIL))
                .thenReturn(member);

        when(member.getTrip()).thenReturn(trip);
        when(member.getUser()).thenReturn(user);
        when(user.getBudgetCeiling()).thenReturn(null);
        when(trip.getId()).thenReturn(TRIP_ID);
        when(trip.getDestination()).thenReturn("Goa");
        when(tripCategoryBudgetRepository.findByTripIdAndCategoryIgnoreCase(TRIP_ID, "Restaurant"))
                .thenReturn(java.util.Optional.empty());

        when(venueRepository
                .findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of());
    }

    private RecommendationRequest validRequest() {
        RecommendationRequest request = new RecommendationRequest();
        request.setStartTime(LocalTime.of(19, 0));
        request.setEndTime(LocalTime.of(20, 0));
        request.setBudgetPerPerson(new BigDecimal("100.00"));
        request.setAnchorLat(15.4909);
        request.setAnchorLng(73.8278);
        request.setRadiusKm(2.0);
        request.setBufferMinutes(30);
        request.setAttendeeDietaryRequirements(List.of());
        return request;
    }

    private Venue venue(
            Long id,
            String name,
            String price,
            LocalTime opens,
            LocalTime closes,
            double lat,
            double lng,
            String rating,
            int popularity,
            Set<String> tags) {

        Venue venue = new Venue();
        venue.setDestination("Goa");
        venue.setName(name);
        venue.setCategory("Restaurant");
        venue.setPricePerPerson(new BigDecimal(price));
        venue.setHoursOpen(opens);
        venue.setHoursClose(closes);
        venue.setLat(lat);
        venue.setLng(lng);
        venue.setRating(new BigDecimal(rating));
        venue.setPopularityScore(popularity);
        venue.setDietaryTags(tags);
        venue.setDescription("Test venue");
        venue.setActive(true);

        return venue;
    }

    @Test
    void recommendationMustRequireTripMembership() {
        when(authorizationService.requireMembership(TRIP_ID, EMAIL))
                .thenThrow(new IllegalArgumentException("You are not a member"));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.recommend(TRIP_ID, EMAIL, validRequest())
        );

        verifyNoInteractions(venueRepository);
    }

    @Test
    void recommendationMustRejectInvalidBudget() {
        RecommendationRequest request = validRequest();
        request.setBudgetPerPerson(BigDecimal.ZERO);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.recommend(TRIP_ID, EMAIL, request)
        );

        verifyNoInteractions(venueRepository);
    }

    @Test
    void recommendationMustRejectInvalidTimeRange() {
        RecommendationRequest request = validRequest();
        request.setStartTime(LocalTime.of(20, 0));
        request.setEndTime(LocalTime.of(19, 0));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.recommend(TRIP_ID, EMAIL, request)
        );
    }

    @Test
    void recommendationMustRejectInvalidCoordinates() {
        RecommendationRequest request = validRequest();
        request.setAnchorLat(91.0);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.recommend(TRIP_ID, EMAIL, request)
        );
    }

    @Test
    void recommendationMustEnforceAllHardConstraints() {
        RecommendationRequest request = validRequest();
        request.setAttendeeDietaryRequirements(
                List.of(Set.of("Vegetarian", "Vegan"))
        );

        Venue eligible = venue(
                1L, "Eligible Restaurant", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90,
                Set.of("Vegetarian", "Vegan")
        );

        Venue overBudget = venue(
                2L, "Expensive Restaurant", "120.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "5.0", 100,
                Set.of("Vegetarian", "Vegan")
        );

        Venue missingDietaryTag = venue(
                3L, "Non Vegan Restaurant", "70.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.8", 95,
                Set.of("Vegetarian")
        );

        Venue closesTooEarly = venue(
                4L, "Early Closing Restaurant", "70.00",
                LocalTime.of(9, 0), LocalTime.of(20, 15),
                15.4909, 73.8278, "4.8", 95,
                Set.of("Vegetarian", "Vegan")
        );

        Venue tooFarAway = venue(
                5L, "Distant Restaurant", "70.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.5200, 73.8278, "4.8", 95,
                Set.of("Vegetarian", "Vegan")
        );

        when(venueRepository
                .findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(
                        eligible,
                        overBudget,
                        missingDietaryTag,
                        closesTooEarly,
                        tooFarAway
                ));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());
        assertEquals(
                "Eligible Restaurant",
                response.getRecommendations().get(0).name()
        );
    }

    @Test
    void dietaryRequirementsMustBeMatchedWithoutCaseSensitivity() {
        RecommendationRequest request = validRequest();
        request.setAttendeeDietaryRequirements(
                List.of(Set.of("VEGETARIAN"))
        );

        Venue eligible = venue(
                6L, "Vegetarian Restaurant", "60.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.0", 80,
                Set.of("vegetarian")
        );

        when(venueRepository
                .findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(eligible));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());
    }

    @Test
    void rankingMustUseFortyThirtyThirtyWeights() {
        RecommendationRequest request = validRequest();

        Venue venue = venue(
                7L, "Ranking Test Restaurant", "50.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.0", 80,
                Set.of()
        );

        when(venueRepository
                .findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(venue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());

        RecommendationResponse.Candidate candidate =
                response.getRecommendations().get(0);

        assertEquals(1.0, candidate.proximityScore(), 0.0001);
        assertEquals(0.8, candidate.ratingPopularityScore(), 0.0001);
        assertEquals(0.5, candidate.budgetHeadroomScore(), 0.0001);

        // (40% x 1.0) + (30% x 0.8) + (30% x 0.5) = 0.79
        assertEquals(0.79, candidate.finalScore(), 0.0001);
    }

    @Test
    void venueWithoutVerifiedRankingMetadataMustNotBeRecommended() {
        RecommendationRequest request = validRequest();

        Venue venue = venue(
                8L, "Unrated Restaurant", "50.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.0", 80,
                Set.of()
        );

        venue.setRating(null);

        when(venueRepository
                .findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(venue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertTrue(response.getRecommendations().isEmpty());
        assertTrue(response.getMessage().contains("No venues"));
    }

    @Test
    void recommendationMustReturnClearMessageWhenNoVenueMatches() {
        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, validRequest());

        assertTrue(response.getRecommendations().isEmpty());
        assertTrue(response.getMessage().contains("No venues"));
        assertEquals("Goa", response.getDestination());
    }

    @Test
    void recommendationMustUsePersonalBudgetWhenRequestBudgetIsOmitted() {
        RecommendationRequest request = validRequest();
        request.setBudgetPerPerson(null);

        when(user.getBudgetCeiling()).thenReturn(new BigDecimal("100.00"));

        Venue eligible = venue(
                20L, "Personal Budget Venue", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90, Set.of()
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(eligible));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());
        assertEquals(0.2,
                response.getRecommendations().get(0).budgetHeadroomScore(),
                0.0001);
        verifyNoInteractions(tripCategoryBudgetRepository);
    }

    @Test
    void recommendationMustUseGroupCategoryBudgetWhenPersonalBudgetIsAbsent() {
        RecommendationRequest request = validRequest();
        request.setBudgetPerPerson(null);

        when(user.getBudgetCeiling()).thenReturn(null);
        when(groupBudget.getBudgetCeiling()).thenReturn(new BigDecimal("100.00"));

        when(tripCategoryBudgetRepository.findByTripIdAndCategoryIgnoreCase(
                TRIP_ID, "Restaurant"))
                .thenReturn(java.util.Optional.of(groupBudget));

        Venue eligible = venue(
                21L, "Group Budget Venue", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90, Set.of()
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(eligible));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());
        assertEquals(0.2,
                response.getRecommendations().get(0).budgetHeadroomScore(),
                0.0001);
    }

    @Test
    void recommendationMustReturnNoCandidatesWhenNoBudgetCeilingExists() {
        RecommendationRequest request = validRequest();
        request.setBudgetPerPerson(null);

        when(user.getBudgetCeiling()).thenReturn(null);

        Venue venue = venue(
                22L, "Venue Without Budget", "50.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90, Set.of()
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(venue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertTrue(response.getRecommendations().isEmpty());
        assertTrue(response.getMessage().contains("budget ceiling"));
    }

    @Test
    void explicitRequestBudgetMustOverridePersonalAndGroupBudgets() {
        RecommendationRequest request = validRequest();
        request.setBudgetPerPerson(new BigDecimal("100.00"));

        when(user.getBudgetCeiling()).thenReturn(new BigDecimal("40.00"));

        Venue venue = venue(
                23L, "Request Budget Venue", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90, Set.of()
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(venue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());
        assertEquals(0.2,
                response.getRecommendations().get(0).budgetHeadroomScore(),
                0.0001);
        verifyNoInteractions(tripCategoryBudgetRepository);
    }

    @Test
    void savedDietaryPreferencesMustBeAppliedWhenRequestOmitsThem() {
        RecommendationRequest request = validRequest();
        request.setAttendeeDietaryRequirements(null);

        UserDietaryPreference savedVegan = mock(UserDietaryPreference.class);
        when(savedVegan.getDietaryTag()).thenReturn("Vegan");
        when(dietaryPreferenceRepository.findByUserId(99L))
                .thenReturn(List.of(savedVegan));

        Venue nonVeganVenue = venue(
                30L, "Vegetarian Only Restaurant", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90,
                Set.of("Vegetarian")
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(nonVeganVenue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertTrue(response.getRecommendations().isEmpty());
        verify(dietaryPreferenceRepository).findByUserId(99L);
    }

    @Test
    void explicitAttendeeRequirementsMustOverrideSavedPreferences() {
        RecommendationRequest request = validRequest();
        request.setAttendeeDietaryRequirements(
                List.of(Set.of("Vegetarian"))
        );

        UserDietaryPreference savedVegan = mock(UserDietaryPreference.class);
        when(savedVegan.getDietaryTag()).thenReturn("Vegan");

        Venue vegetarianVenue = venue(
                31L, "Vegetarian Restaurant", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90,
                Set.of("Vegetarian")
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(vegetarianVenue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertEquals(1, response.getRecommendations().size());
        assertEquals(
                "Vegetarian Restaurant",
                response.getRecommendations().get(0).name()
        );
        verify(dietaryPreferenceRepository, never()).findByUserId(99L);
    }

    @Test
    void requirementsFromMultipleAttendeesMustBeCombinedStrictly() {
        RecommendationRequest request = validRequest();
        request.setAttendeeDietaryRequirements(
                List.of(Set.of("Vegan"), Set.of("Halal"))
        );

        Venue veganOnlyVenue = venue(
                32L, "Vegan Only Restaurant", "80.00",
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                15.4909, 73.8278, "4.5", 90,
                Set.of("Vegan")
        );

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(veganOnlyVenue));

        RecommendationResponse response =
                service.recommend(TRIP_ID, EMAIL, request);

        assertTrue(response.getRecommendations().isEmpty());
        verify(dietaryPreferenceRepository, never()).findByUserId(99L);
    }}