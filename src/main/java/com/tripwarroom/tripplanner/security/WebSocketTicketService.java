package com.tripwarroom.tripplanner.security;

import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WebSocketTicketService {

    private static final long TICKET_LIFETIME_SECONDS = 60;

    private final ConcurrentHashMap<String, TicketData> tickets =
            new ConcurrentHashMap<>();

    public Ticket issue(Long tripId, String email) {
        if (tripId == null || email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip ID and authenticated user are required");
        }

        Instant now = Instant.now();
        tickets.entrySet().removeIf(
                entry -> !entry.getValue().expiresAt().isAfter(now));

        String value = UUID.randomUUID().toString();
        Instant expiresAt = now.plusSeconds(TICKET_LIFETIME_SECONDS);

        tickets.put(value, new TicketData(tripId, email, expiresAt));

        return new Ticket(value, TICKET_LIFETIME_SECONDS);
    }

    public Optional<TicketData> consume(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }

        TicketData data = tickets.remove(value);

        if (data == null || !data.expiresAt().isAfter(Instant.now())) {
            return Optional.empty();
        }

        return Optional.of(data);
    }

    public record Ticket(String ticket, long expiresInSeconds) {}

    public record TicketData(
            Long tripId,
            String email,
            Instant expiresAt) {}
}