package com.tripwarroom.tripplanner.realtime;

import com.tripwarroom.tripplanner.service.TripReconnectSnapshotService;

import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.TripAnalyticsEvent.EventType;
import com.tripwarroom.tripplanner.security.WebSocketTicketService;
import com.tripwarroom.tripplanner.service.TripAuthorizationService;
import com.tripwarroom.tripplanner.service.TripRealtimeHub;
import com.tripwarroom.tripplanner.service.TripAnalyticsService;
import com.tripwarroom.tripplanner.service.TripChatService;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketSession;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TripWebSocketHandler implements WebSocketHandler {

    private final WebSocketTicketService ticketService;
    private final TripRealtimeHub realtimeHub;
    private final TripChatService chatService;
    private final TripAuthorizationService authorizationService;
    private final TripAnalyticsService analyticsService;
    private final TripReconnectSnapshotService reconnectSnapshotService;
    private final com.tripwarroom.tripplanner.service.TripLeaderDisconnectService leaderDisconnectService;
    private final ConcurrentHashMap<Long, AtomicLong> leaderDisconnectGenerations = new ConcurrentHashMap<>();

    public TripWebSocketHandler(
            WebSocketTicketService ticketService,
            TripRealtimeHub realtimeHub,
            TripChatService chatService,
            TripAuthorizationService authorizationService,
            TripAnalyticsService analyticsService,
            TripReconnectSnapshotService reconnectSnapshotService,
            com.tripwarroom.tripplanner.service.TripLeaderDisconnectService leaderDisconnectService) {

        this.ticketService = ticketService;
        this.realtimeHub = realtimeHub;
        this.chatService = chatService;
        this.authorizationService = authorizationService;
        this.analyticsService = analyticsService;
        this.reconnectSnapshotService = reconnectSnapshotService;
        this.leaderDisconnectService = leaderDisconnectService;
    }

    @Override
    public Mono<Void> handle(WebSocketSession session) {

        System.out.println("WS HANDLER REACHED: " +
                session.getHandshakeInfo().getUri().getPath());

        String path = session.getHandshakeInfo().getUri().getPath();
        String[] parts = path.split("/");

        if (parts.length != 4 || !"trips".equals(parts[2])) {
            return session.close(CloseStatus.BAD_DATA);
        }

        Long pathTripId;

        try {
            pathTripId = Long.parseLong(parts[3]);
        } catch (NumberFormatException exception) {
            return session.close(CloseStatus.BAD_DATA);
        }

        String ticket = getQueryParameter(
                session.getHandshakeInfo().getUri().getRawQuery(),
                "ticket"
        );

        return Mono.fromCallable(() -> {
                    Optional<WebSocketTicketService.TicketData> optional =
                            ticketService.consume(ticket);

                    if (optional.isEmpty()) {
                        throw new SecurityException(
                                "Invalid or expired WebSocket ticket");
                    }

                    WebSocketTicketService.TicketData data =
                            optional.get();

                    if (!data.tripId().equals(pathTripId)) {
                        throw new SecurityException(
                                "WebSocket ticket trip mismatch");
                    }

                    authorizationService.requireMembership(
                            data.tripId(), data.email());

                    return data;
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(data -> connect(session, data))
                .onErrorResume(error -> {
                    System.err.println("WS CONNECTION REJECTED: " +
                            error.getClass().getName() + " - " +
                            error.getMessage());
                    error.printStackTrace();

                    return session.close(CloseStatus.POLICY_VIOLATION);
                });
    }

    private Mono<Void> connect(
            WebSocketSession session,
            WebSocketTicketService.TicketData data) {

        return Mono.fromCallable(() -> {

                    Long tripId = data.tripId();
                    String email = data.email();

                    // Recheck membership and current role for this connection.
                    TripMember member =
                            authorizationService.requireMembership(
                                    tripId, email);

                    boolean planner = isPlannerRole(member.getRole());
                    boolean leader = member.getRole() == TripMember.Role.LEADER;
                    Long userId = member.getUser().getId();

                    // Every physical WebSocket connection gets its own ID.
                    String connectionId = UUID.randomUUID().toString();

                    boolean firstConnection =
                            realtimeHub.registerParticipant(tripId, email);

                    if (leader) {
                        leaderDisconnectGenerations
                                .computeIfAbsent(tripId, id -> new AtomicLong())
                                .incrementAndGet();
                    }

                    boolean analyticsRecorded = false;
                    boolean sessionStartedRecorded = false;

                    if (planner) {
                        try {
                            analyticsService.recordEvent(
                                    tripId,
                                    email,
                                    EventType.PLANNER_JOINED,
                                    connectionId,
                                    null
                            );
                            analyticsRecorded = true;
                        } catch (Exception exception) {
                            System.err.println(
                                    "Could not record planner join analytics for trip "
                                            + tripId + ": "
                                            + exception.getClass().getSimpleName());
                        }
                    }

                    if (firstConnection) {
                        try {
                            analyticsService.recordEvent(
                                    tripId, email,
                                    EventType.SESSION_STARTED, null, null);
                            sessionStartedRecorded = true;
                        } catch (Exception exception) {
                            System.err.println(
                                    "Could not record session start for trip "
                                    + tripId + ": "
                                    + exception.getClass().getSimpleName());
                        }
                    }

                    // Preserve the existing one-event-per-participant behavior.
                    if (firstConnection) {
                        realtimeHub.publish(
                                tripId,
                                realtimeHub.presenceEvent(
                                        tripId, email, "joined")
                        );
                    }

                    return new ConnectionContext(
                            tripId,
                            email,
                            userId,
                            connectionId,
                            planner,
                            leader,
                            analyticsRecorded,
                            sessionStartedRecorded
                    );
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(context -> runConnection(session, context));
    }

    private Mono<Void> runConnection(
            WebSocketSession session,
            ConnectionContext context) {

        Long tripId = context.tripId();
        String email = context.email();

        Flux<String> outgoingEvents =
                realtimeHub.eventsWithPresenceSnapshot(
                        tripId,
                        () -> reconnectSnapshotService.createSnapshot(
                                tripId, email))
                .doOnNext(event -> {
                    if (isRemovalForUser(event, context.userId())) {
                        System.out.println(
                                "Closing WebSocket for removed participant. Trip: "
                                        + tripId + ", user: " + context.userId());

                        session.close(CloseStatus.POLICY_VIOLATION).subscribe();
                    }
                })
                .doOnSubscribe(s ->
                        System.out.println("WS OUTGOING: subscribed for trip " + tripId))
                .doOnNext(event ->
                        System.out.println("WS OUTGOING: message generated, length=" + event.length()))
                .doOnError(error -> {
                    System.err.println("WS OUTGOING ERROR for trip " + tripId);
                    error.printStackTrace();
                })
                .doFinally(signal ->
                        System.out.println("WS OUTGOING finished: " + signal));

        Mono<Void> outgoing = session.send(
                outgoingEvents.map(session::textMessage)
        );

        Mono<Void> incoming = session.receive()
                .map(message -> message.getPayloadAsText())
                .flatMap(content ->
                        handleIncomingMessage(tripId, email, content))
                .then();

        return outgoing.and(incoming)
                .doFinally(signal -> {
                    System.out.println(
                            "WebSocket connection ended. Cleanup triggered for trip "
                                    + context.tripId()
                                    + ", email=" + context.email()
                                    + ", leader=" + context.leader()
                                    + ", signal=" + signal);
                    cleanupConnection(context);
                });
    }

    private void cleanupConnection(ConnectionContext context) {

        Long tripId = context.tripId();
        String email = context.email();

        boolean lastConnection =
                realtimeHub.unregisterParticipant(tripId, email);

        if (lastConnection && context.leader()) {
            scheduleLeaderHandover(context);
        }

        if (lastConnection) {
            realtimeHub.publish(
                    tripId,
                    realtimeHub.presenceEvent(
                            tripId, email, "left")
            );
        }

        // Persist session end only when the participant's final connection closes.
        if (lastConnection || context.analyticsRecorded()) {

            Mono.fromRunnable(() -> {
                if (lastConnection && context.sessionStartedRecorded()) {
                    analyticsService.recordEvent(
                            tripId, email,
                            EventType.SESSION_ENDED, null, null);
                }

                if (context.analyticsRecorded()) {
                    analyticsService.recordEvent(
                            tripId, email,
                            EventType.PLANNER_LEFT,
                            context.connectionId(), null);
                }
            })
            .subscribeOn(Schedulers.boundedElastic())
            .subscribe(
                    null,
                    error -> System.err.println(
                            "Could not record connection analytics for trip "
                                    + tripId + ": "
                                    + error.getClass().getSimpleName())
            );
        }
    }

    private boolean isRemovalForUser(String event, Long userId) {
        if (event == null || userId == null) {
            return false;
        }

        boolean removalEvent = Pattern.compile(
                "\"event\"\\s*:\\s*\"trip\\.member\\.removed\""
        ).matcher(event).find();

        String userIdPattern = "\"userId\"\\s*:\\s*"
                + Pattern.quote(userId.toString())
                + "(?=\\s*[,}])";

        return removalEvent
                && Pattern.compile(userIdPattern).matcher(event).find();
    }

    private boolean isPlannerRole(TripMember.Role role) {
        return role == TripMember.Role.PLANNER
                || role == TripMember.Role.LEADER
                || role == TripMember.Role.ADMIN;
    }

    private Mono<Void> handleIncomingMessage(
            Long tripId, String email, String content) {

        if (isTypingEvent(content)) {

            return Mono.<Void>fromRunnable(() -> {

                TripMember member =
                        authorizationService.requireMembership(tripId, email);

                authorizationService.requireRoomOpen(tripId, member);

                if (member.isMuted()) {
                    return;
                }

                boolean typing = extractTypingState(content);

                String event = "{\"type\":\"chat.typing\","
                        + "\"tripId\":" + tripId
                        + ",\"email\":\"" + escapeJson(email) + "\""
                        + ",\"isTyping\":" + typing
                        + ",\"ts\":" + System.currentTimeMillis()
                        + "}";

                realtimeHub.publish(tripId, event);

            }).subscribeOn(Schedulers.boundedElastic());
        }

        return Mono.fromCallable(() ->
                        chatService.sendMessage(tripId, email, content))
                .subscribeOn(Schedulers.boundedElastic())
                .then()
                .onErrorResume(error -> {
                    String errorEvent =
                            "{\"type\":\"chat.error\","
                                    + "\"message\":\""
                                    + escapeJson(error.getMessage())
                                    + "\"}";

                    realtimeHub.publish(tripId, errorEvent);
                    return Mono.empty();
                });
    }

    private boolean isTypingEvent(String content) {
        if (content == null) {
            return false;
        }

        return Pattern.compile(
                "\"type\"\\s*:\\s*\"chat\\.typing\""
        ).matcher(content).find();
    }

    private boolean extractTypingState(String content) {
        Matcher matcher = Pattern.compile(
                "\"isTyping\"\\s*:\\s*(true|false)",
                Pattern.CASE_INSENSITIVE
        ).matcher(content);

        return matcher.find()
                && Boolean.parseBoolean(matcher.group(1));
    }

    private String getQueryParameter(String query, String key) {
        if (query == null || query.isBlank()) {
            return null;
        }

        for (String parameter : query.split("&")) {
            String[] pair = parameter.split("=", 2);

            String name = URLDecoder.decode(
                    pair[0], StandardCharsets.UTF_8);

            if (key.equals(name)) {
                return pair.length == 2
                        ? URLDecoder.decode(
                                pair[1], StandardCharsets.UTF_8)
                        : "";
            }
        }

        return null;
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "Request failed";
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

    private void scheduleLeaderHandover(ConnectionContext context) {
        Long tripId = context.tripId();

        AtomicLong generationCounter =
                leaderDisconnectGenerations.computeIfAbsent(
                        tripId, id -> new AtomicLong());

        long expectedGeneration = generationCounter.get();

        System.out.println(
                "Leader disconnected. Starting 30-second handover grace period for trip "
                        + tripId);

        Mono.delay(Duration.ofSeconds(30))
                .flatMap(ignored -> Mono.fromCallable(() -> {
                    if (generationCounter.get() != expectedGeneration) {
                        return java.util.Map.of(
                                "transferred", false,
                                "reason", "Leader reconnected; handover cancelled");
                    }

                    if (realtimeHub.isParticipantConnected(
                            tripId, context.email())) {
                        return java.util.Map.of(
                                "transferred", false,
                                "reason", "Leader is connected");
                    }

                    return leaderDisconnectService.transferAfterLeaderDisconnect(
                            tripId, context.userId(), context.email());
                }).subscribeOn(Schedulers.boundedElastic()))
                .subscribe(
                        result -> System.out.println(
                                "Automatic Leader handover result for trip "
                                        + tripId + ": " + result),
                        error -> System.err.println(
                                "Automatic Leader handover failed for trip "
                                        + tripId + ": " + error.getMessage()));
    }
    private record ConnectionContext(
            Long tripId,
            String email,
            Long userId,
            String connectionId,
            boolean planner,
            
            boolean leader,
            boolean analyticsRecorded,
            boolean sessionStartedRecorded) {
    }
}