package com.tripwarroom.tripplanner.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TripRealtimeHubTest {

    private TripRealtimeHub hub;

    @BeforeEach
    void setUp() {
        hub = new TripRealtimeHub();
    }

    @Test
    void firstConnectionRegistersParticipant() {
        assertTrue(hub.registerParticipant(1L, "leader@example.com"));
        assertEquals(1, hub.participantCount(1L));
    }

    @Test
    void multipleConnectionsCountAsOneParticipant() {
        assertTrue(hub.registerParticipant(1L, "leader@example.com"));

        assertFalse(hub.registerParticipant(1L, "leader@example.com"));

        assertEquals(1, hub.participantCount(1L));
    }

    @Test
    void participantRemainsPresentUntilLastConnectionCloses() {
        hub.registerParticipant(1L, "leader@example.com");
        hub.registerParticipant(1L, "leader@example.com");

        assertFalse(
                hub.unregisterParticipant(1L, "leader@example.com")
        );

        assertEquals(1, hub.participantCount(1L));

        assertTrue(
                hub.unregisterParticipant(1L, "leader@example.com")
        );

        assertEquals(0, hub.participantCount(1L));
    }

    @Test
    void snapshotContainsCurrentParticipants() {
        hub.registerParticipant(1L, "leader@example.com");
        hub.registerParticipant(1L, "planner@example.com");

        String snapshot = hub.presenceSnapshot(1L);

        assertTrue(snapshot.contains("trip.presence.snapshot"));
        assertTrue(snapshot.contains("leader@example.com"));
        assertTrue(snapshot.contains("planner@example.com"));
        assertTrue(snapshot.contains("\"participantCount\":2"));
    }

    @Test
    void differentTripsMaintainIndependentPresence() {
        hub.registerParticipant(1L, "leader@example.com");
        hub.registerParticipant(2L, "planner@example.com");

        assertEquals(1, hub.participantCount(1L));
        assertEquals(1, hub.participantCount(2L));
    }

    @Test
    void unknownParticipantCannotBeUnregistered() {
        assertFalse(
                hub.unregisterParticipant(1L, "unknown@example.com")
        );

        assertEquals(0, hub.participantCount(1L));
    }
}
