
package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ItineraryMoveRequest;
import com.tripwarroom.tripplanner.entity.ItineraryItem;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.Venue;

import com.tripwarroom.tripplanner.repository.ItineraryItemRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;
import com.tripwarroom.tripplanner.repository.VenueRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ItineraryServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long ITEM_ID = 10L;
    private static final String USER_EMAIL = "planner@example.com";

    @Mock
    private ItineraryItemRepository itineraryItemRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private TripAuthorizationService tripAuthorizationService;

    @Mock
    private TripRealtimeEventPublisher realtimeEventPublisher;

    @Mock
    private TripConflictTrackingService conflictTrackingService;
    private ItineraryService itineraryService;

    @BeforeEach
    void setUp() {
        itineraryService = new ItineraryService(
                itineraryItemRepository,
                tripRepository,
                userRepository,
                venueRepository,
                tripAuthorizationService,
                realtimeEventPublisher,
                null,
                conflictTrackingService
        );
    }

    @Test
    void addItineraryItemMustAllowOnlyPlannerAndLeaderRoles() {

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.addItineraryItem(
                        TRIP_ID,
                        USER_EMAIL,
                        null,
                        0,
                        null,
                        null
                )
        );

        verify(tripAuthorizationService).requireAnyRole(
                TRIP_ID,
                USER_EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        );
    }

    @Test
    void addItineraryItemMustStopWhenAuthorizationRejectsUser() {

        doThrow(new IllegalArgumentException("Permission denied"))
                .when(tripAuthorizationService)
                .requireAnyRole(
                        TRIP_ID,
                        USER_EMAIL,
                        TripMember.Role.PLANNER,
                        TripMember.Role.LEADER
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.addItineraryItem(
                        TRIP_ID,
                        USER_EMAIL,
                        1L,
                        0,
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0)
                )
        );

        verifyNoInteractions(
                tripRepository,
                userRepository,
                venueRepository,
                itineraryItemRepository
        );
    }

    @Test
    void changeLifecycleMustRequireLeaderRole() {

        TripMember member = mock(TripMember.class);

        when(tripAuthorizationService.requireMembership(
                TRIP_ID,
                USER_EMAIL
        )).thenReturn(member);

        doThrow(new IllegalArgumentException("Leader permission required"))
                .when(tripAuthorizationService)
                .requireLeader(member);

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.changeLifecycle(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL,
                        ItineraryItem.LifecycleStage.VOTING
                )
        );

        verify(tripAuthorizationService).requireLeader(member);
        verifyNoInteractions(itineraryItemRepository);
    }

    @Test
    void leaderMustPassAuthorizationBeforeLifecycleValidation() {

        TripMember member = mock(TripMember.class);

        when(tripAuthorizationService.requireMembership(
                TRIP_ID,
                USER_EMAIL
        )).thenReturn(member);

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.changeLifecycle(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL,
                        null
                )
        );

        verify(tripAuthorizationService).requireLeader(member);
        verifyNoInteractions(itineraryItemRepository);
    }

    @Test
    void leaderCanMoveDraftingItemToVoting() {

        TripMember member = authorizeLeader();

        ItineraryItem item = createItem(
                ItineraryItem.LifecycleStage.DRAFTING
        );
        stubResponse(item);

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        when(itineraryItemRepository.save(item)).thenReturn(item);

        var response = itineraryService.changeLifecycle(
                TRIP_ID,
                ITEM_ID,
                USER_EMAIL,
                ItineraryItem.LifecycleStage.VOTING
        );

        assertEquals(
                ItineraryItem.LifecycleStage.VOTING,
                item.getLifecycleStage()
        );

        assertEquals("VOTING", response.getLifecycleStage());

        verify(itineraryItemRepository).save(item);
        verify(tripAuthorizationService).requireLeader(member);
    }

    @Test
    void leaderCanMoveVotingItemToLocked() {

        authorizeLeader();

        ItineraryItem item = createItem(
                ItineraryItem.LifecycleStage.VOTING
        );
        stubResponse(item);

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        when(itineraryItemRepository.save(item)).thenReturn(item);

        var response = itineraryService.changeLifecycle(
                TRIP_ID,
                ITEM_ID,
                USER_EMAIL,
                ItineraryItem.LifecycleStage.LOCKED
        );

        assertEquals(
                ItineraryItem.LifecycleStage.LOCKED,
                item.getLifecycleStage()
        );

        assertEquals("LOCKED", response.getLifecycleStage());

        verify(itineraryItemRepository).save(item);
    }

    @Test
    void leaderCannotSkipDirectlyFromDraftingToLocked() {

        authorizeLeader();

        ItineraryItem item = createItem(
                ItineraryItem.LifecycleStage.DRAFTING
        );

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.changeLifecycle(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL,
                        ItineraryItem.LifecycleStage.LOCKED
                )
        );

        assertEquals(
                ItineraryItem.LifecycleStage.DRAFTING,
                item.getLifecycleStage()
        );

        verify(itineraryItemRepository, never()).save(any());
    }

    @Test
    void lockedItemCannotBeChangedThroughOrdinaryLifecycleOperation() {

        authorizeLeader();

        ItineraryItem item = createItem(
                ItineraryItem.LifecycleStage.LOCKED
        );

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.changeLifecycle(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL,
                        ItineraryItem.LifecycleStage.DRAFTING
                )
        );

        assertEquals(
                ItineraryItem.LifecycleStage.LOCKED,
                item.getLifecycleStage()
        );

        verify(itineraryItemRepository, never()).save(any());
    }

    @Test
    void leaderCanOverrideLockedItem() {

        authorizeLeader();

        ItineraryItem item = createItem(
                ItineraryItem.LifecycleStage.LOCKED
        );
        stubResponse(item);

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        when(itineraryItemRepository.save(item)).thenReturn(item);

        var response = itineraryService.overrideLock(
                TRIP_ID,
                ITEM_ID,
                USER_EMAIL
        );

        assertEquals(
                ItineraryItem.LifecycleStage.DRAFTING,
                item.getLifecycleStage()
        );

        assertEquals("DRAFTING", response.getLifecycleStage());

        verify(itineraryItemRepository).save(item);
    }

    @Test
    void plannerCannotOverrideLockedItem() {

        TripMember member = authorizeLeader();

        doThrow(new IllegalArgumentException("Leader permission required"))
                .when(tripAuthorizationService)
                .requireLeader(member);

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.overrideLock(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL
                )
        );

        verify(tripAuthorizationService).requireLeader(member);
        verifyNoInteractions(itineraryItemRepository);
    }

    @Test
    void viewerCannotOverrideLockedItem() {

        TripMember member = authorizeLeader();

        doThrow(new IllegalArgumentException("Leader permission required"))
                .when(tripAuthorizationService)
                .requireLeader(member);

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.overrideLock(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL
                )
        );

        verify(tripAuthorizationService).requireLeader(member);
        verifyNoInteractions(itineraryItemRepository);
    }

    @Test
    void leaderCannotOverrideAnItemThatIsNotLocked() {

        authorizeLeader();

        ItineraryItem item = createItem(
                ItineraryItem.LifecycleStage.VOTING
        );

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.overrideLock(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL
                )
        );

        assertEquals(
                ItineraryItem.LifecycleStage.VOTING,
                item.getLifecycleStage()
        );

        verify(itineraryItemRepository, never()).save(any());
    }

    @Test
    void sameDayTripMustAllowDayIndexZero() {

        assertDayIndexAccepted(
                LocalDate.of(2026, 11, 14),
                LocalDate.of(2026, 11, 14),
                0
        );
    }

    @Test
    void multiDayTripMustAllowItsLastCalendarDay() {

        assertDayIndexAccepted(
                LocalDate.of(2026, 11, 14),
                LocalDate.of(2026, 11, 16),
                2
        );
    }

    @Test
    void itineraryMustRejectDayIndexBeyondTripDates() {

        Trip trip = mock(Trip.class);

        when(trip.getStartDate()).thenReturn(
                LocalDate.of(2026, 11, 14)
        );

        when(trip.getEndDate()).thenReturn(
                LocalDate.of(2026, 11, 16)
        );

        when(tripAuthorizationService.requireAnyRole(
                TRIP_ID,
                USER_EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        )).thenReturn(null);

        when(tripRepository.findByIdWithOptimisticBoardLock(TRIP_ID))
                .thenReturn(Optional.of(trip));

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.addItineraryItem(
                        TRIP_ID,
                        USER_EMAIL,
                        5L,
                        3,
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0)
                )
        );

        verify(venueRepository, never()).findByIdAndActiveTrue(any());
    }


    @Test
    void addOverlappingActivityMustRecordConflict() {

        Trip trip = mock(Trip.class);
        ItineraryItem conflictingItem = mock(ItineraryItem.class);

        when(trip.getStartDate()).thenReturn(
                LocalDate.of(2026, 11, 14)
        );
        when(trip.getEndDate()).thenReturn(
                LocalDate.of(2026, 11, 16)
        );

        when(tripAuthorizationService.requireAnyRole(
                TRIP_ID,
                USER_EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        )).thenReturn(null);

        when(tripRepository.findByIdWithOptimisticBoardLock(TRIP_ID))
                .thenReturn(Optional.of(trip));

        when(conflictingItem.getId()).thenReturn(20L);

        when(itineraryItemRepository
                .findFirstByTrip_IdAndDayIndexAndStartTimeLessThanAndEndTimeGreaterThanOrderByIdAsc(
                        TRIP_ID,
                        0,
                        LocalTime.of(11, 0),
                        LocalTime.of(10, 0)
                )).thenReturn(Optional.of(conflictingItem));

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.addItineraryItem(
                        TRIP_ID,
                        USER_EMAIL,
                        5L,
                        0,
                        LocalTime.of(10, 0),
                        LocalTime.of(11, 0)
                )
        );

        verify(conflictTrackingService).flagConflict(
                TRIP_ID,
                USER_EMAIL,
                null,
                20L,
                0,
                LocalTime.of(10, 0),
                LocalTime.of(11, 0),
                "ADD"
        );

        verify(itineraryItemRepository, never()).save(any());
    }

    @Test
    void stalePositionVersionMustRejectMoveAndReturnCurrentState() {

        Trip trip = mock(Trip.class);
        ItineraryItem item = mock(ItineraryItem.class);
        Venue venue = mock(Venue.class);

        when(trip.getId()).thenReturn(TRIP_ID);
        when(trip.getStartDate()).thenReturn(
                LocalDate.of(2026, 11, 14)
        );
        when(trip.getEndDate()).thenReturn(
                LocalDate.of(2026, 11, 16)
        );

        when(tripAuthorizationService.requireAnyRole(
                TRIP_ID,
                USER_EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        )).thenReturn(null);

        when(tripRepository.findByIdWithOptimisticBoardLock(TRIP_ID))
                .thenReturn(Optional.of(trip));

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(item));

        when(item.getLifecycleStage())
                .thenReturn(ItineraryItem.LifecycleStage.DRAFTING);
        when(item.getPositionVersion()).thenReturn(3);
        when(item.getTrip()).thenReturn(trip);
        when(item.getVenue()).thenReturn(venue);
        when(item.getId()).thenReturn(ITEM_ID);
        when(item.getDayIndex()).thenReturn(0);
        when(item.getPositionIndex()).thenReturn(2);
        when(item.getStartTime()).thenReturn(LocalTime.of(10, 0));
        when(item.getEndTime()).thenReturn(LocalTime.of(11, 0));

        when(venue.getId()).thenReturn(5L);
        when(venue.getName()).thenReturn("Test Venue");
        when(venue.getCategory()).thenReturn("Restaurant");

        ItineraryMoveRequest request = new ItineraryMoveRequest();
        request.setDayIndex(0);
        request.setStartTime(LocalTime.of(12, 0));
        request.setEndTime(LocalTime.of(13, 0));
        request.setExpectedPositionVersion(2);

        ItineraryMoveConflictException exception = assertThrows(
                ItineraryMoveConflictException.class,
                () -> itineraryService.moveItineraryItem(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL,
                        request
                )
        );

        assertEquals(
                ITEM_ID,
                exception.getCurrentState().getId()
        );
        assertEquals(
                3,
                exception.getCurrentState().getPositionVersion()
        );

        verify(itineraryItemRepository, never())
                .findOverlappingItemsExcluding(
                        any(),
                        any(),
                        any(),
                        any(),
                        any()
                );
        verify(itineraryItemRepository, never()).save(any());
        verify(itineraryItemRepository, never()).saveAll(any());
        verify(realtimeEventPublisher, never()).publishAfterCommit(
                any(),
                any(),
                any()
        );
    }
    @Test
    void movingActivityIntoOccupiedTimeMustRecordConflict() {

        Trip trip = mock(Trip.class);
        ItineraryItem movingItem = mock(ItineraryItem.class);
        ItineraryItem conflictingItem = mock(ItineraryItem.class);

        when(trip.getStartDate()).thenReturn(
                LocalDate.of(2026, 11, 14)
        );
        when(trip.getEndDate()).thenReturn(
                LocalDate.of(2026, 11, 16)
        );

        when(tripAuthorizationService.requireAnyRole(
                TRIP_ID,
                USER_EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        )).thenReturn(null);

        when(tripRepository.findByIdWithOptimisticBoardLock(TRIP_ID))
                .thenReturn(Optional.of(trip));

        when(itineraryItemRepository.findByIdAndTripId(
                ITEM_ID,
                TRIP_ID
        )).thenReturn(Optional.of(movingItem));

        when(movingItem.getLifecycleStage())
                .thenReturn(ItineraryItem.LifecycleStage.DRAFTING);

        when(movingItem.getPositionVersion()).thenReturn(0);
        when(conflictingItem.getId()).thenReturn(20L);

        when(itineraryItemRepository.findOverlappingItemsExcluding(
                TRIP_ID,
                0,
                LocalTime.of(12, 0),
                LocalTime.of(13, 0),
                ITEM_ID
        )).thenReturn(List.of(conflictingItem));

        ItineraryMoveRequest request = new ItineraryMoveRequest();
        request.setDayIndex(0);
        request.setStartTime(LocalTime.of(12, 0));
        request.setEndTime(LocalTime.of(13, 0));
        request.setExpectedPositionVersion(0);

        assertThrows(
                IllegalArgumentException.class,
                () -> itineraryService.moveItineraryItem(
                        TRIP_ID,
                        ITEM_ID,
                        USER_EMAIL,
                        request
                )
        );

        verify(conflictTrackingService).flagConflict(
                TRIP_ID,
                USER_EMAIL,
                ITEM_ID,
                20L,
                0,
                LocalTime.of(12, 0),
                LocalTime.of(13, 0),
                "MOVE"
        );

        verify(itineraryItemRepository, never()).moveIfVersionMatches(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
        );
    }
    private void assertDayIndexAccepted(
            LocalDate startDate,
            LocalDate endDate,
            int dayIndex
    ) {

        Trip trip = mock(Trip.class);
        Venue venue = mock(Venue.class);
        User user = mock(User.class);

        when(trip.getStartDate()).thenReturn(startDate);
        when(trip.getEndDate()).thenReturn(endDate);
        when(trip.getDestination()).thenReturn("Mumbai");

        when(venue.getDestination()).thenReturn("Mumbai");

        when(tripAuthorizationService.requireAnyRole(
                TRIP_ID,
                USER_EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        )).thenReturn(null);

        when(tripRepository.findByIdWithOptimisticBoardLock(TRIP_ID))
                .thenReturn(Optional.of(trip));

        when(venueRepository.findByIdAndActiveTrue(5L))
                .thenReturn(Optional.of(venue));

        when(userRepository.findByEmail(USER_EMAIL))
                .thenReturn(Optional.of(user));

        when(itineraryItemRepository.save(any(ItineraryItem.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = itineraryService.addItineraryItem(
                TRIP_ID,
                USER_EMAIL,
                5L,
                dayIndex,
                LocalTime.of(10, 0),
                LocalTime.of(11, 0)
        );

        assertEquals(dayIndex, response.getDayIndex());
    }

    private TripMember authorizeLeader() {

        TripMember member = mock(TripMember.class);

        when(tripAuthorizationService.requireMembership(
                TRIP_ID,
                USER_EMAIL
        )).thenReturn(member);

        return member;
    }

    private ItineraryItem createItem(
            ItineraryItem.LifecycleStage stage
    ) {

        ItineraryItem item = new ItineraryItem();

        item.setTrip(mock(Trip.class));
        item.setVenue(mock(Venue.class));
        item.setPinnedBy(mock(User.class));
        item.setDayIndex(0);
        item.setStartTime(LocalTime.of(10, 0));
        item.setEndTime(LocalTime.of(11, 0));
        item.setLifecycleStage(stage);

        return item;
    }

    private void stubResponse(ItineraryItem item) {

        when(item.getTrip().getId()).thenReturn(TRIP_ID);

        when(item.getVenue().getId()).thenReturn(5L);
        when(item.getVenue().getName()).thenReturn("Test Venue");
        when(item.getVenue().getCategory()).thenReturn("Restaurant");

        when(item.getPinnedBy().getId()).thenReturn(2L);
        when(item.getPinnedBy().getFullName()).thenReturn("Test Leader");
    }
}


