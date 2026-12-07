# WebSocket Protocol Notes
## AI Trip War Room

### 1. Endpoint

The trip WebSocket endpoint is:

```text
/ws/trips/{tripId}?ticket={single-use-ticket}
```

Obtain a ticket through the authenticated endpoint:

```text
POST /api/auth/ws-ticket?tripId={tripId}
```

The ticket is short-lived and single-use. The WebSocket handler validates the ticket, trip ID and trip membership.

Do not use a long-lived access token as a URL query parameter.

### 2. Connection sequence

1. Authenticate through the REST login endpoint.
2. Request a WebSocket ticket for a trip.
3. Open the WebSocket connection with that ticket.
4. The server validates the ticket and membership.
5. The participant is registered in the real-time hub.
6. The client receives presence information and a trip state snapshot.
7. The client listens for real-time events.

### 3. Snapshot and reconnect

A newly connected client receives a snapshot containing persisted itinerary and budget information, along with presence information.

The snapshot is intended to help a participant synchronize after connecting or reconnecting.

A complete missed-event recovery guarantee must still be verified through a disconnect/reconnect acceptance test.

### 4. Event categories

Implemented event categories include:

- Presence joined and left
- Chat message
- Chat typing
- Chat reaction changes
- Itinerary board updates
- Voting updates
- Room lock updates
- Participant mute/removal updates
- Leadership transfer
- Trip state snapshot

Exact event payloads should be taken from the corresponding event publisher and handler implementations.

### 5. Leader disconnect policy

The implementation uses a 30-second grace period:

1. Detect the Leader's final connection closing.
2. Start the grace period.
3. Cancel handover if the same Leader reconnects in time.
4. Otherwise select an eligible connected, attending, unmuted Planner.
5. Persist the leadership transfer and publish an event.
6. If no eligible Planner is connected, retain the existing Leader assignment.

The candidate selection and multi-instance behavior require additional final verification.

### 6. Security notes

- Tickets are short-lived and single-use.
- Membership is checked on connection.
- Removed participants' active sockets are closed.
- Muted participants are restricted from selected collaboration actions.
- Never share live ticket values in logs, screenshots or project documentation.

### 7. Verification status

Ticket-based connection, initial snapshots and live message delivery have been exercised.

Final testing should also verify:
- reconnect after a real disconnect;
- missed-event recovery;
- multiple simultaneous connections;
- role changes while connected;
- muted-user typing and reaction restrictions;
- behavior when the final Leader connection closes.