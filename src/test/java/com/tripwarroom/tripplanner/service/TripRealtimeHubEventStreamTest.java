package com.tripwarroom.tripplanner.service;

import org.junit.jupiter.api.Test;
import reactor.core.Disposable;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TripRealtimeHubEventStreamTest {

    @Test
    void newSubscriberReceivesSnapshotBeforeLiveEvents() throws Exception {
        TripRealtimeHub hub = new TripRealtimeHub();
        BlockingQueue<String> received = new LinkedBlockingQueue<>();

        Disposable subscription =
                hub.eventsWithPresenceSnapshot(10L).subscribe(received::offer);

        try {
            String snapshot = received.poll(2, TimeUnit.SECONDS);

            assertNotNull(snapshot, "Presence snapshot was not received");
            assertTrue(snapshot.contains(
                    "\"event\":\"trip.presence.snapshot\""));

            hub.publish(10L, "live-event");

            String liveEvent = received.poll(2, TimeUnit.SECONDS);

            assertEquals("live-event", liveEvent);
        } finally {
            subscription.dispose();
        }
    }

    @Test
    void newSubscriberDoesNotReceiveOldEvents() throws Exception {
        TripRealtimeHub hub = new TripRealtimeHub();

        hub.publish(20L, "old-event");

        BlockingQueue<String> received = new LinkedBlockingQueue<>();

        Disposable subscription =
                hub.eventsWithPresenceSnapshot(20L).subscribe(received::offer);

        try {
            String snapshot = received.poll(2, TimeUnit.SECONDS);

            assertNotNull(snapshot, "Presence snapshot was not received");
            assertTrue(snapshot.contains(
                    "\"event\":\"trip.presence.snapshot\""));

            hub.publish(20L, "new-event");

            String liveEvent = received.poll(2, TimeUnit.SECONDS);

            assertEquals("new-event", liveEvent);
            assertFalse(received.contains("old-event"));
        } finally {
            subscription.dispose();
        }
    }

    @Test
    void reentrantPublishingDeliversBothEventsInOrder() throws Exception {
        TripRealtimeHub hub = new TripRealtimeHub();
        BlockingQueue<String> received = new LinkedBlockingQueue<>();

        Disposable subscription = hub.events(30L).subscribe(event -> {
            received.offer(event);

            if ("first-event".equals(event)) {
                hub.publish(30L, "second-event");
            }
        });

        try {
            hub.publish(30L, "first-event");

            assertEquals(
                    "first-event",
                    received.poll(2, TimeUnit.SECONDS));

            assertEquals(
                    "second-event",
                    received.poll(2, TimeUnit.SECONDS));
        } finally {
            subscription.dispose();
        }
    }
}
