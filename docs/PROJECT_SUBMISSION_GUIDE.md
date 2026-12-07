# AI Trip War Room
## Project Submission and Backend Guide

### 1. Project overview
AI Trip War Room is a collaborative group trip-planning backend.
It provides trip rooms, itinerary management, group communication,
venue recommendations, budget tracking, voting, and real-time updates.

This project is an independent implementation inspired by collaborative
trip-planning products. It is not an official Airbnb product.

### 2. Technology stack
- Java 21
- Spring Boot
- Spring WebFlux
- Spring Security
- JWT authentication
- PostgreSQL
- Spring Data JPA / Hibernate
- WebSocket real-time communication
- Maven
- Optional OpenAI-compatible AI Concierge provider

PostgreSQL is the selected persistence technology.

### 3. Architecture
The backend is organized around these responsibilities:

1. REST API layer:
   Receives authenticated HTTP requests and returns API responses.

2. Security layer:
   Validates access tokens, applies role restrictions, and issues
   short-lived WebSocket connection tickets.

3. Business services:
   Handle trips, membership, itinerary changes, voting, budgets,
   venue catalog management, recommendations, and Concierge requests.

4. Real-time gateway:
   Authenticates WebSocket tickets, manages presence, sends chat and
   board events, and supplies reconnect snapshots.

5. Persistence:
   Stores users, trips, members, itinerary items, venues, chat,
   votes, expenses, refresh tokens, and analytics events in PostgreSQL.

### 4. Implemented feature areas
The current codebase includes implementations for:

- User registration and login
- JWT access tokens and refresh-token rotation
- Trip creation and invite-code joining
- Trip membership and participant capacity
- Leader, Planner, and Viewer role handling
- Trip lifecycle transitions
- Itinerary creation, ordering, and version-aware moves
- Optimistic concurrency conflict responses
- Item lifecycle and lock override
- Persistent group chat and emoji reactions
- WebSocket tickets, presence, and real-time event delivery
- Reconnect snapshots containing itinerary and budget state
- Leader mute, participant removal, and leadership transfer
- Automatic leader handover after a disconnect grace period
- Room locking
- Budget and expense functionality
- Venue catalog management and CSV import
- Group dietary and budget-aware recommendations
- AI Concierge database retrieval, hard constraints, ranking,
  and source citations
- Optional external AI answer generation with deterministic fallback
- User dashboard, preferences, and analytics

Implementation does not automatically mean every feature has passed
runtime or acceptance testing. See the verification section below.

### 5. API overview
The following are important API route groups. Check the controller
classes for exact request fields and response schemas.

Authentication:
- POST /api/auth/register
- POST /api/auth/login
- POST /api/auth/refresh
- POST /api/auth/logout
- GET /api/auth/me
- POST /api/auth/ws-ticket

Trips:
- POST /api/v1/trips
- Trip membership and invite-code routes are provided by trip controllers.
- PATCH /api/v1/trips/{tripId}/status/live
- PATCH /api/v1/trips/{tripId}/status/finalize

Itinerary:
- /api/v1/trips/{tripId}/itinerary

Chat:
- /api/v1/trips/{tripId}/chat
- /api/v1/chat/emojis

Venue catalog:
- /api/v1/venues
- POST /api/v1/venues/import

Concierge:
- POST /api/v1/trips/{tripId}/concierge/questions

WebSocket:
- /ws/trips/{tripId}?ticket={single-use-ticket}

Other controller groups provide budget, voting, recommendations,
dashboard, preferences, analytics, room controls, and leadership controls.

### 6. Local setup
Requirements:
- JDK 21
- PostgreSQL
- Maven wrapper included in the backend project

Create the PostgreSQL database used by the application, then configure
these environment variables in the terminal before starting the backend:

- DB_PASSWORD
- JWT_SECRET

The JWT secret must use the format expected by the existing JwtService.
Do not commit real secrets or paste them into project documentation.

The optional AI integration uses:
- CONCIERGE_AI_ENABLED
- CONCIERGE_AI_API_KEY
- CONCIERGE_AI_BASE_URL
- CONCIERGE_AI_MODEL
- CONCIERGE_AI_TIMEOUT_SECONDS

Keep the optional AI integration disabled unless a valid provider key
has been configured securely.

### 7. Build and run
From the backend directory:

```powershell
.\mvnw.cmd clean compile
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

The full test suite should be run before submission. Record the actual
test count and results from the final run.

### 8. Suggested demonstration sequence
1. Register two or more users and authenticate them.
2. Create a trip as the Leader.
3. Join another participant using the invite code.
4. Show the participant roles and trip membership.
5. Connect participants using authenticated WebSocket tickets.
6. Add and reorder itinerary items.
7. Demonstrate a stale-version conflict response.
8. Send a chat message and show its live delivery.
9. Demonstrate voting and vote resolution.
10. Show budget and expense information.
11. Request venue recommendations using group constraints.
12. Ask the AI Concierge a question and show its supporting citations.
13. Demonstrate Leader controls and room locking.
14. Show dashboard and analytics responses.

Only demonstrate steps that have been successfully verified in the
final test and rehearsal.

### 9. Verification status
Compilation is not equivalent to runtime verification.

Maintain a separate requirement checklist with these statuses:
- Pending
- In progress
- Implemented but unverified
- Verified

A requirement should be marked Verified only after the relevant
implementation and appropriate test evidence are available.

### 10. Known limitations and items requiring final verification
- External AI answer generation is optional and disabled by default.
- Database-grounded retrieval and constraint filtering are implemented;
  a full embedding/vector-search document RAG pipeline is not established.
- AI provider responses, citation validation, timeout handling, and
  deterministic fallback require runtime verification.
- CSV upload needs runtime testing, including invalid rows and file limits.
- Dashboard, analytics reconciliation, and preference endpoints need
  final API verification.
- WebSocket reconnect snapshots are implemented; recovery after an
  actual disconnect and missed-event sequence needs final verification.
- Performance targets must be measured rather than assumed.
- The backend-only demonstration does not include a completed frontend.

### 11. Final submission checklist
- [ ] Run the complete Maven test suite.
- [ ] Verify application startup against PostgreSQL.
- [ ] Verify the documented API routes.
- [ ] Rehearse the two-client WebSocket demonstration.
- [ ] Verify recommendation constraints and citations.
- [ ] Verify budget calculations and role restrictions.
- [ ] Record measured performance results.
- [ ] Confirm no secrets are committed.
- [ ] Include setup instructions and known limitations.
- [ ] Keep the final PRD requirement checklist with evidence.
