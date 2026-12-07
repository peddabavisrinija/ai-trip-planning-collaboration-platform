package com.tripwarroom.tripplanner.service;

import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.core.publisher.Sinks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Supplier;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.scheduler.Schedulers;

@Component
public class TripRealtimeHub {

    private final Map<Long, TripState> trips = new ConcurrentHashMap<>();

    public Flux<String> events(Long tripId) {
        return state(tripId).events.asFlux()
                .doOnSubscribe(subscription ->
                        System.out.println(
                                "WebSocket subscribed to trip events: " + tripId));
    }

    public Flux<String> eventsWithPresenceSnapshot(Long tripId) {
        return eventsWithPresenceSnapshot(tripId, null);
    }

    public Flux<String> eventsWithPresenceSnapshot(
            Long tripId,
            Supplier<String> stateSnapshotSupplier) {

        return Flux.<String>create(sink -> {
            TripState state = state(tripId);

            synchronized (state) {
                sink.next(createPresenceSnapshot(tripId, state));

                if (stateSnapshotSupplier != null) {
                    sink.next(stateSnapshotSupplier.get());
                }

                Disposable subscription = state.events.asFlux()
                        .subscribe(sink::next, sink::error, sink::complete);

                sink.onDispose(subscription::dispose);
            }
        }, FluxSink.OverflowStrategy.BUFFER)
        .subscribeOn(Schedulers.boundedElastic());
    }

    public void publish(Long tripId, String eventJson) {
        if (tripId == null || eventJson == null || eventJson.isBlank()) {
            return;
        }

        TripState state = state(tripId);

        synchronized (state) {
            state.pendingEvents.offer(eventJson);

            if (state.drainingEvents) {
                return;
            }

            state.drainingEvents = true;
        }

        drainEvents(tripId, state);
    }

    private void drainEvents(Long tripId, TripState state) {
        while (true) {
            String nextEvent;

            synchronized (state) {
                nextEvent = state.pendingEvents.poll();

                if (nextEvent == null) {
                    state.drainingEvents = false;
                    return;
                }
            }

            Sinks.EmitResult result = state.events.tryEmitNext(nextEvent);

            if (result.isFailure()
                    && result != Sinks.EmitResult.FAIL_ZERO_SUBSCRIBER) {
                System.err.println(
                        "Trip event delivery failed. Trip ID: "
                                + tripId + ", result: " + result);
            }
        }
    }

    public boolean registerParticipant(Long tripId, String email) {
        if (tripId == null || email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip ID and participant are required");
        }

        TripState state = state(tripId);

        synchronized (state) {
            Integer existing = state.connections.get(email);

            state.connections.put(
                    email,
                    existing == null ? 1 : existing + 1
            );

            return existing == null;
        }
    }

    public boolean unregisterParticipant(Long tripId, String email) {
        if (tripId == null || email == null) {
            return false;
        }

        TripState state = state(tripId);

        synchronized (state) {
            Integer existing = state.connections.get(email);

            if (existing == null) {
                return false;
            }

            if (existing <= 1) {
                state.connections.remove(email);
                return true;
            }

            state.connections.put(email, existing - 1);
            return false;
        }
    }

    public boolean isParticipantConnected(Long tripId, String email) {
        if (tripId == null || email == null || email.isBlank()) {
            return false;
        }

        TripState state = state(tripId);

        synchronized (state) {
            return state.connections.containsKey(email);
        }
    }
    public int participantCount(Long tripId) {
        if (tripId == null) {
            return 0;
        }

        TripState state = state(tripId);

        synchronized (state) {
            return state.connections.size();
        }
    }

    public String presenceEvent(Long tripId, String email, String action) {
        TripState state = state(tripId);

        synchronized (state) {
            int count = state.connections.size();

            String legacyType = "joined".equals(action)
                    ? "presence.joined"
                    : "presence.left";

            return "{"
                    + "\"type\":\"" + legacyType + "\","
                    + "\"event\":\"trip.presence.update\","
                    + "\"tripId\":" + tripId + ","
                    + "\"payload\":{"
                    + "\"participantId\":\"" + escape(email) + "\","
                    + "\"action\":\"" + escape(action) + "\","
                    + "\"participantCount\":" + count
                    + "},"
                    + "\"email\":\"" + escape(email) + "\","
                    + "\"ts\":" + System.currentTimeMillis()
                    + "}";
        }
    }

    public String presenceSnapshot(Long tripId) {
        return createPresenceSnapshot(tripId, state(tripId));
    }

    private String createPresenceSnapshot(Long tripId, TripState state) {
        List<String> participants;

        synchronized (state) {
            participants = new ArrayList<>(state.connections.keySet());
        }

        StringBuilder ids = new StringBuilder();

        for (int i = 0; i < participants.size(); i++) {
            if (i > 0) {
                ids.append(",");
            }

            ids.append("\"")
                    .append(escape(participants.get(i)))
                    .append("\"");
        }

        return "{"
                + "\"event\":\"trip.presence.snapshot\","
                + "\"tripId\":" + tripId + ","
                + "\"payload\":{"
                + "\"participants\":[" + ids + "],"
                + "\"participantCount\":" + participants.size()
                + "},"
                + "\"ts\":" + System.currentTimeMillis()
                + "}";
    }

    private TripState state(Long tripId) {
        if (tripId == null) {
            throw new IllegalArgumentException("Trip ID is required");
        }

        return trips.computeIfAbsent(tripId, id -> new TripState());
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static class TripState {
        private final Sinks.Many<String> events =
                Sinks.many().multicast().directBestEffort();

        private final Map<String, Integer> connections = new HashMap<>();
        private final Queue<String> pendingEvents = new ArrayDeque<>();
        private boolean drainingEvents;
    }
}

