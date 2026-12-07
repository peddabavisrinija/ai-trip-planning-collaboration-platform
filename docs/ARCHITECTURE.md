# System Architecture
## AI Trip War Room

### 1. Selected technology stack

- Java 21
- Spring Boot
- Spring WebFlux
- Spring Security
- Spring Data JPA / Hibernate
- PostgreSQL
- JWT authentication
- WebSocket
- Maven

PostgreSQL is the selected database. The PRD permits PostgreSQL as an alternative to MongoDB for the Java/Spring Boot implementation.

### 2. Logical architecture

```text
Clients / API consumers
        |
        v
REST API Controllers
        |
        v
Authentication and Authorization
        |
        v
Business Services
  |       |        |         |
  v       v        v         v
Trips  Itinerary  Budget   Concierge
  |       |        |         |
  +-------+--------+---------+
                  |
                  v
          PostgreSQL / JPA

WebSocket clients
        |
        v
WebSocket Handler
        |
        v
Realtime Hub / Event Publisher
        |
        +---- Presence events
        +---- Chat events
        +---- Itinerary updates
        +---- Voting events
        +---- Leadership events
        |
        v
Connected trip participants
```

### 3. REST API layer

Controllers expose HTTP endpoints for authentication, trips, itinerary, chat, budgets, voting, recommendations, analytics, dashboards and venue management.

Controllers delegate business operations to services. Blocking JPA work is scheduled on bounded elastic execution where used by reactive controllers.

### 4. Security layer

- Users authenticate through registration and login.
- Access tokens are JWTs.
- Refresh tokens are opaque random values; their hashes are stored in PostgreSQL.
- Membership and role checks are applied to protected trip actions.
- WebSocket connections use short-lived, single-use tickets.
- Venue catalog management is restricted to company administrators.

### 5. Real-time collaboration

The WebSocket handler authenticates the ticket and checks trip membership.

The real-time hub manages connected participants and broadcasts events. A newly connected participant receives presence information and a state snapshot containing itinerary and budget data.

Itinerary changes use version-aware updates. Stale position versions are rejected with a conflict response rather than silently overwriting a concurrent move.

### 6. Persistence

PostgreSQL stores the principal application records, including:

- Users and refresh tokens
- Trips and trip memberships
- Itinerary items and votes
- Venue metadata and dietary tags
- Chat messages and reactions
- Expenses and budget data
- Analytics events

Hibernate/JPA manages persistence mappings and schema updates.

### 7. AI Concierge

The Concierge retrieves active venue records from PostgreSQL, applies hard constraints, calculates recommendation scores and returns supporting source citations.

An optional external AI-compatible provider can generate a natural-language response using retrieved venue evidence. If that provider is unavailable or returns unacceptable output, the service retains its deterministic database-based answer.

This is not yet a full embedding/vector-search document RAG implementation.

### 8. Important concurrency decision

Itinerary ordering uses position versions and optimistic concurrency. A client submits its last-seen item version. If that version is stale, the service returns a conflict and the current item state.

A trip-level optimistic version also protects concurrent board changes. This avoids relying on pessimistic row locks for ordinary itinerary moves.

### 9. Current architectural limitations

- Real-time hub state is in memory; multi-instance distributed fanout has not been established.
- Full document RAG and vector retrieval are not established.
- Performance objectives have not yet been measured.
- The current implementation is backend-focused; a completed client application is not established.