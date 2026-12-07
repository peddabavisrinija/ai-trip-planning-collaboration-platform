package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.repository.TripRepository;

import jakarta.persistence.EntityNotFoundException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripLifecycleServiceTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripAuthorizationService authorizationService;

    @Mock
    private TripRealtimeEventPublisher eventPublisher;

    @InjectMocks
    private TripLifecycleService lifecycleService;

    private Trip createTrip(Trip.Status status) {
        Trip trip = new Trip();
        trip.setStatus(status);
        return trip;
    }

    private TripMember createLeader() {
        TripMember member = new TripMember();
        member.setRole(TripMember.Role.LEADER);
        return member;
    }

    @Test
    void leaderCanStartDraftingTrip() {
        Trip trip = createTrip(Trip.Status.DRAFTING);

        when(authorizationService.requireMembership(1L, "leader@example.com"))
                .thenReturn(createLeader());

        when(tripRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(trip));

        when(tripRepository.save(trip)).thenReturn(trip);

        Trip result = lifecycleService.changeStatus(
                1L,
                "leader@example.com",
                Trip.Status.LIVE
        );

        assertThat(result.getStatus()).isEqualTo(Trip.Status.LIVE);

        verify(tripRepository).save(trip);

        verify(eventPublisher).publishAfterCommit(
                eq(1L),
                eq("trip.status.update"),
                any()
        );
    }

    @Test
    void leaderCanFinalizeLiveTrip() {
        Trip trip = createTrip(Trip.Status.LIVE);

        when(authorizationService.requireMembership(1L, "leader@example.com"))
                .thenReturn(createLeader());

        when(tripRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(trip));

        when(tripRepository.save(trip)).thenReturn(trip);

        Trip result = lifecycleService.changeStatus(
                1L,
                "leader@example.com",
                Trip.Status.FINALIZED
        );

        assertThat(result.getStatus()).isEqualTo(Trip.Status.FINALIZED);

        verify(eventPublisher).publishAfterCommit(
                eq(1L),
                eq("trip.status.update"),
                any()
        );
    }

    @Test
    void cannotFinalizeDraftingTripDirectly() {
        Trip trip = createTrip(Trip.Status.DRAFTING);

        when(authorizationService.requireMembership(1L, "leader@example.com"))
                .thenReturn(createLeader());

        when(tripRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(trip));

        assertThatThrownBy(() ->
                lifecycleService.changeStatus(
                        1L,
                        "leader@example.com",
                        Trip.Status.FINALIZED
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid trip status transition");

        verify(tripRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void rejectsMissingTrip() {
        when(authorizationService.requireMembership(99L, "leader@example.com"))
                .thenReturn(createLeader());

        when(tripRepository.findByIdForUpdate(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                lifecycleService.changeStatus(
                        99L,
                        "leader@example.com",
                        Trip.Status.LIVE
                )
        ).isInstanceOf(EntityNotFoundException.class);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void rejectsNullTargetStatus() {
        assertThatThrownBy(() ->
                lifecycleService.changeStatus(
                        1L,
                        "leader@example.com",
                        null
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Target trip status");

        verifyNoInteractions(tripRepository);
        verifyNoInteractions(eventPublisher);
    }
}