package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ConciergeQuestionRequest;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.UserDietaryPreference;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConciergeServiceTest {

    private TripAuthorizationService authorizationService;
    private VenueRepository venueRepository;
    private TripMemberRepository tripMemberRepository;
    private UserDietaryPreferenceRepository dietaryRepository;
    private UserRepository userRepository;
    private TripCategoryBudgetRepository categoryBudgetRepository;
    private ConciergeService conciergeService;

    @BeforeEach
    void setUp() {
        authorizationService = mock(TripAuthorizationService.class);
        venueRepository = mock(VenueRepository.class);
        tripMemberRepository = mock(TripMemberRepository.class);
        dietaryRepository = mock(UserDietaryPreferenceRepository.class);
        userRepository = mock(UserRepository.class);
        categoryBudgetRepository = mock(TripCategoryBudgetRepository.class);

        // Keep the original compatibility setup for the existing tests.
        conciergeService = new ConciergeService(
                authorizationService, venueRepository);
    }

    private void prepareTripMembership() {
        TripMember member = mock(TripMember.class);
        Trip trip = mock(Trip.class);

        when(member.getTrip()).thenReturn(trip);
        when(trip.getDestination()).thenReturn("Goa");

        when(authorizationService.requireMembership(
                1L, "planner@example.com")).thenReturn(member);
    }

    private void prepareAdvancedConcierge(List<Venue> venues) {
        prepareTripMembership();

        User requestingUser = mock(User.class);
        when(userRepository.findByEmail("planner@example.com"))
                .thenReturn(Optional.of(requestingUser));

        when(tripMemberRepository.findByTripId(1L))
                .thenReturn(List.of());

        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(venues);

        conciergeService = new ConciergeService(
                authorizationService,
                venueRepository,
                null,
                tripMemberRepository,
                dietaryRepository,
                userRepository,
                categoryBudgetRepository);
    }

    private ConciergeQuestionRequest advancedRequest() {
        ConciergeQuestionRequest request = new ConciergeQuestionRequest();
        request.setQuestion("recommend restaurants");
        request.setOriginLat(15.2993);
        request.setOriginLng(74.124);
        request.setRadiusKm(2.0);
        request.setBufferMinutes(30);
        request.setBudgetCeiling(new BigDecimal("1000"));
        return request;
    }

    private Venue createVenue() {
        Venue venue = new Venue();
        venue.setDestination("Goa");
        venue.setName("Goa Vegan Restaurant");
        venue.setCategory("Restaurant");
        venue.setPricePerPerson(new BigDecimal("800"));
        venue.setHoursOpen(LocalTime.of(9, 0));
        venue.setHoursClose(LocalTime.of(22, 0));
        venue.setLat(15.2993);
        venue.setLng(74.124);
        venue.setDietaryTags(Set.of("Vegan", "Vegetarian"));
        venue.setDescription("Vegan-friendly restaurant");
        venue.setRating(new BigDecimal("4.2"));
        venue.setPopularityScore(70);
        venue.setActive(true);
        return venue;
    }

    @Test
    void shouldReturnMatchingVenueWithCitation() {
        prepareTripMembership();
        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(createVenue()));

        var response = conciergeService.ask(
                1L, "planner@example.com",
                "Which restaurants have vegan options?");

        assertTrue(response.isAnswered());
        assertEquals(1, response.getRetrievedCount());
        assertEquals(1, response.getCitations().size());
        assertEquals("Goa Vegan Restaurant",
                response.getCitations().get(0).getVenueName());
        assertTrue(response.getCitations().get(0)
                .getSourceFields().contains("dietaryTags"));
        assertEquals(new BigDecimal("800"),
                response.getCitations().get(0).getPricePerPerson());
    }

    @Test
    void shouldReturnNoAnswerWhenNoVenueMatches() {
        prepareTripMembership();
        when(venueRepository.findByDestinationIgnoreCaseAndActiveTrue("Goa"))
                .thenReturn(List.of(createVenue()));

        var response = conciergeService.ask(
                1L, "planner@example.com",
                "What is the population of Mars?");

        assertFalse(response.isAnswered());
        assertEquals(0, response.getRetrievedCount());
        assertTrue(response.getCitations().isEmpty());
    }

    @Test
    void shouldRejectBlankQuestion() {
        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "planner@example.com", "   "));
        verifyNoInteractions(authorizationService, venueRepository);
    }

    @Test
    void shouldRejectQuestionLongerThan1000Characters() {
        String question = "a".repeat(1001);
        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "planner@example.com", question));
    }

    @Test
    void shouldRejectUserWhoIsNotTripMember() {
        when(authorizationService.requireMembership(
                1L, "outsider@example.com"))
                .thenThrow(new IllegalArgumentException(
                        "You are not a member of this trip"));

        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "outsider@example.com",
                        "Which restaurants have vegan options?"));

        verifyNoInteractions(venueRepository);
    }

    @Test
    void distanceShouldBeZeroForSameCoordinates() {
        assertEquals(0.0,
                ConciergeService.calculateDistanceKm(
                        15.2993, 74.124, 15.2993, 74.124),
                0.0001);
    }

    @Test
    void openingHoursMustContainSlotAndBuffer() {
        assertTrue(ConciergeService.fitsHours(
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                LocalTime.of(10, 0), LocalTime.of(11, 0), 30));

        assertFalse(ConciergeService.fitsHours(
                LocalTime.of(9, 0), LocalTime.of(22, 0),
                LocalTime.of(8, 0), LocalTime.of(11, 0), 30));
    }

    @Test
    void recommendationScoreUsesFortyThirtyThirtyWeights() {
        double score = ConciergeService.calculateRecommendationScore(
                0, 2,
                new BigDecimal("5.0"), 100,
                new BigDecimal("50"), new BigDecimal("100"));

        assertEquals(85.0, score, 0.001);
    }

    @Test
    void advancedSearchShouldExcludeVenueAboveBudgetCeiling() {
        Venue venue = createVenue();
        prepareAdvancedConcierge(List.of(venue));

        ConciergeQuestionRequest request = advancedRequest();
        request.setBudgetCeiling(new BigDecimal("700"));

        var response = conciergeService.ask(
                1L, "planner@example.com", request);

        assertFalse(response.isAnswered());
        assertEquals(0, response.getRetrievedCount());
    }

    @Test
    void advancedSearchShouldExcludeVenueOutsideRadius() {
        Venue venue = createVenue();
        venue.setLat(15.50);
        venue.setLng(74.124);

        prepareAdvancedConcierge(List.of(venue));

        ConciergeQuestionRequest request = advancedRequest();
        request.setRadiusKm(2.0);

        var response = conciergeService.ask(
                1L, "planner@example.com", request);

        assertFalse(response.isAnswered());
        assertEquals(0, response.getRetrievedCount());
    }

    @Test
    void advancedSearchShouldEnforceOpeningHoursWithBuffer() {
        Venue venue = createVenue();
        prepareAdvancedConcierge(List.of(venue));

        ConciergeQuestionRequest request = advancedRequest();
        request.setRequestedStartTime(LocalTime.of(8, 0));
        request.setRequestedEndTime(LocalTime.of(9, 0));
        request.setBufferMinutes(30);

        var response = conciergeService.ask(
                1L, "planner@example.com", request);

        assertFalse(response.isAnswered());
        assertEquals(0, response.getRetrievedCount());
    }

    @Test
    void advancedSearchShouldRequireDietaryTagsOfAttendingMembers() {
        Venue matchingVenue = createVenue();

        Venue nonMatchingVenue = createVenue();
        nonMatchingVenue.setName("Vegetarian Only Restaurant");
        nonMatchingVenue.setDietaryTags(Set.of("Vegetarian"));

        TripMember attendingMember = mock(TripMember.class);
        User attendingUser = mock(User.class);
        when(attendingMember.isAttending()).thenReturn(true);
        when(attendingMember.getUser()).thenReturn(attendingUser);
        when(attendingUser.getId()).thenReturn(22L);

        UserDietaryPreference preference =
                mock(UserDietaryPreference.class);
        when(preference.getDietaryTag()).thenReturn("Vegan");

        prepareAdvancedConcierge(
                List.of(matchingVenue, nonMatchingVenue));

        when(tripMemberRepository.findByTripId(1L))
                .thenReturn(List.of(attendingMember));
        when(dietaryRepository.findByUserId(22L))
                .thenReturn(List.of(preference));

        var response = conciergeService.ask(
                1L, "planner@example.com", advancedRequest());

        assertTrue(response.isAnswered());
        assertEquals(1, response.getRetrievedCount());
        assertEquals("Goa Vegan Restaurant",
                response.getCitations().get(0).getVenueName());
    }
    @Test
    void advancedSearchShouldIgnoreDietaryPreferencesOfNonAttendingMembers() {
        Venue venue = createVenue();
        venue.setDietaryTags(Set.of("Vegetarian"));

        TripMember nonAttendingMember = mock(TripMember.class);
        User nonAttendingUser = mock(User.class);

        when(nonAttendingMember.isAttending()).thenReturn(false);
        when(nonAttendingMember.getUser()).thenReturn(nonAttendingUser);
        when(nonAttendingUser.getId()).thenReturn(33L);

        prepareAdvancedConcierge(List.of(venue));

        when(tripMemberRepository.findByTripId(1L))
                .thenReturn(List.of(nonAttendingMember));

        var response = conciergeService.ask(
                1L, "planner@example.com", advancedRequest());

        assertTrue(response.isAnswered());
        assertEquals(1, response.getRetrievedCount());
        verify(dietaryRepository, never()).findByUserId(33L);
    }

    @Test
    void advancedSearchShouldCombineDietaryRequirementsOfAttendingMembers() {
        Venue matchingVenue = createVenue();
        matchingVenue.setDietaryTags(Set.of("Vegan", "Vegetarian"));

        Venue incompleteVenue = createVenue();
        incompleteVenue.setName("Vegan Only Restaurant");
        incompleteVenue.setDietaryTags(Set.of("Vegan"));

        TripMember veganMember = mock(TripMember.class);
        User veganUser = mock(User.class);
        when(veganMember.isAttending()).thenReturn(true);
        when(veganMember.getUser()).thenReturn(veganUser);
        when(veganUser.getId()).thenReturn(41L);

        TripMember vegetarianMember = mock(TripMember.class);
        User vegetarianUser = mock(User.class);
        when(vegetarianMember.isAttending()).thenReturn(true);
        when(vegetarianMember.getUser()).thenReturn(vegetarianUser);
        when(vegetarianUser.getId()).thenReturn(42L);

        UserDietaryPreference veganPreference =
                mock(UserDietaryPreference.class);
        when(veganPreference.getDietaryTag()).thenReturn("Vegan");

        UserDietaryPreference vegetarianPreference =
                mock(UserDietaryPreference.class);
        when(vegetarianPreference.getDietaryTag())
                .thenReturn("Vegetarian");

        prepareAdvancedConcierge(List.of(matchingVenue, incompleteVenue));

        when(tripMemberRepository.findByTripId(1L))
                .thenReturn(List.of(veganMember, vegetarianMember));
        when(dietaryRepository.findByUserId(41L))
                .thenReturn(List.of(veganPreference));
        when(dietaryRepository.findByUserId(42L))
                .thenReturn(List.of(vegetarianPreference));

        var response = conciergeService.ask(
                1L, "planner@example.com", advancedRequest());

        assertTrue(response.isAnswered());
        assertEquals(1, response.getRetrievedCount());
        assertEquals("Goa Vegan Restaurant",
                response.getCitations().get(0).getVenueName());
    }

    @Test
    void advancedSearchShouldExcludeDifferentCategory() {
        Venue venue = createVenue();
        venue.setCategory("Restaurant");

        prepareAdvancedConcierge(List.of(venue));

        ConciergeQuestionRequest request = advancedRequest();
        request.setCategory("Cafe");

        var response = conciergeService.ask(
                1L, "planner@example.com", request);

        assertFalse(response.isAnswered());
        assertEquals(0, response.getRetrievedCount());
    }

    @Test
    void advancedSearchShouldRejectInvalidCoordinates() {
        ConciergeQuestionRequest request = advancedRequest();
        request.setOriginLat(91.0);

        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "planner@example.com", request));

        verifyNoInteractions(authorizationService, venueRepository);
    }

    @Test
    void advancedSearchShouldRejectIncompleteRequestedTimeSlot() {
        ConciergeQuestionRequest request = advancedRequest();
        request.setRequestedStartTime(LocalTime.of(10, 0));

        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "planner@example.com", request));

        verifyNoInteractions(authorizationService, venueRepository);
    }

    @Test
    void advancedSearchShouldRejectInvalidRadius() {
        ConciergeQuestionRequest request = advancedRequest();
        request.setRadiusKm(0.0);

        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "planner@example.com", request));

        verifyNoInteractions(authorizationService, venueRepository);
    }

    @Test
    void advancedSearchShouldRejectBufferAboveMaximum() {
        ConciergeQuestionRequest request = advancedRequest();
        request.setBufferMinutes(241);

        assertThrows(IllegalArgumentException.class,
                () -> conciergeService.ask(
                        1L, "planner@example.com", request));

        verifyNoInteractions(authorizationService, venueRepository);
    }

    @Test
    void advancedSearchShouldApplyDefaultRadiusAndBufferWhenOmitted() {
        Venue venue = createVenue();
        prepareAdvancedConcierge(List.of(venue));

        ConciergeQuestionRequest request = advancedRequest();
        request.setRadiusKm(null);
        request.setBufferMinutes(null);

        var response = conciergeService.ask(
                1L, "planner@example.com", request);

        assertTrue(response.isAnswered());
        assertEquals(1, response.getRetrievedCount());
    }
}