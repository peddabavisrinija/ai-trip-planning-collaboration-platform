# REST API Reference
## AI Trip War Room

This document lists the REST routes identified in the current Spring Boot controller source.

**Base URL:** `http://localhost:8080`

**Authentication:** Protected endpoints require an authenticated user unless the security configuration explicitly permits public access. Use:

`Authorization: Bearer <access-token>`

The WebSocket connection uses a separate single-use ticket. See [WEBSOCKET.md](WEBSOCKET.md).

Route mappings below identify controller routes. They do not, by themselves, document every request field, response schema, validation rule or role restriction. Consult the DTOs, controllers and security configuration for those details.

---

## 1. Authentication and account

Base path: `/api/auth`

| Method | Route | Purpose |
|---|---|---|
| POST | `/register` | Register an account |
| POST | `/login` | Authenticate and obtain tokens |
| POST | `/refresh` | Rotate a refresh token |
| POST | `/logout` | Revoke a refresh token |
| GET | `/me` | Get the authenticated user's profile |
| POST | `/ws-ticket` | Request a trip WebSocket ticket |
| GET | `/me/budget-ceiling` | Get personal budget ceiling |
| PUT | `/me/budget-ceiling` | Update personal budget ceiling |

## 2. User preferences

Base path: `/api/auth/me/preferences`

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/auth/me/preferences` | Read user preferences |
| PUT | `/api/auth/me/preferences` | Update user preferences |

## 3. Trips

Base path: `/api/v1/trips`

| Method | Route | Purpose |
|---|---|---|
| POST | `/api/v1/trips` | Create a trip |
| POST | `/api/v1/trips/join` | Join a trip |
| PATCH | `/api/v1/trips/{tripId}/attendance/me` | Update own attendance |
| PATCH | `/api/v1/trips/{tripId}/status/live` | Start a trip |
| PATCH | `/api/v1/trips/{tripId}/status/finalize` | Finalize a trip |

## 4. Trip dashboard

Base path: `/api/v1/trips/dashboard`

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/v1/trips/dashboard/current` | Get current trips |
| GET | `/api/v1/trips/dashboard/past` | Get past trips |

## 5. Itinerary

Base path: `/api/v1/trips/{tripId}/itinerary`

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/v1/trips/{tripId}/itinerary` | Retrieve itinerary |
| POST | `/api/v1/trips/{tripId}/itinerary` | Add itinerary item |
| PATCH | `/api/v1/trips/{tripId}/itinerary/{itemId}` | Move or update itinerary item |
| PATCH | `/api/v1/trips/{tripId}/itinerary/{itemId}/lifecycle` | Change item lifecycle |
| POST | `/api/v1/trips/{tripId}/itinerary/{itemId}/lock-override` | Request Leader lock override |

Itinerary move requests use position-version information to detect stale updates. A conflicting update can return HTTP 409.

## 6. Voting

Base path: `/api/v1/trips/{tripId}/itinerary/{itemId}/votes`

| Method | Route | Purpose |
|---|---|---|
| POST | `/api/v1/trips/{tripId}/itinerary/{itemId}/votes` | Open a vote |
| POST | `/api/v1/trips/{tripId}/itinerary/{itemId}/votes/{sessionId}/cast` | Cast a vote |
| GET | `/api/v1/trips/{tripId}/itinerary/{itemId}/votes/{sessionId}` | Get vote session |
| POST | `/api/v1/trips/{tripId}/itinerary/{itemId}/votes/{sessionId}/tie-break` | Resolve a tie |
| POST | `/api/v1/trips/{tripId}/itinerary/{itemId}/votes/propose` | Propose an alternative |

## 7. Group chat and reactions

Base path: `/api/v1/trips/{tripId}/chat`

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/v1/trips/{tripId}/chat` | Retrieve chat history |
| POST | `/api/v1/trips/{tripId}/chat` | Send a chat message |
| POST | `/api/v1/trips/{tripId}/chat/{messageId}/reactions` | Add or update a reaction |
| DELETE | `/api/v1/trips/{tripId}/chat/{messageId}/reactions` | Remove a reaction |

Emoji catalogue:

`GET /api/v1/chat/emojis`

## 8. Budget management

Base path: `/api/v1/trips/{tripId}/budget`

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/v1/trips/{tripId}/budget` | Retrieve trip budget |
| POST | `/api/v1/trips/{tripId}/budget/expenses` | Add an expense |

Category budgets:

`PUT /api/v1/trips/{tripId}/category-budgets`

## 9. AI Concierge

Base path: `/api/v1/trips/{tripId}/concierge`

| Method | Route | Purpose |
|---|---|---|
| POST | `/api/v1/trips/{tripId}/concierge/questions` | Ask the trip Concierge |

The advanced Concierge request supports constraints such as budget, category, requested time, location, radius and buffer. The implementation retrieves venue evidence from PostgreSQL. Full document-based vector RAG remains an identified limitation.

## 10. Recommendations

Base path: `/api/v1/trips/{tripId}/recommendations`

| Method | Route | Purpose |
|---|---|---|
| POST | `/api/v1/trips/{tripId}/recommendations` | Request recommendations |
| POST | `/api/v1/trips/{tripId}/recommendations/{venueId}/interaction` | Record recommendation feedback |

## 11. Conflicts and analytics

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/v1/trips/{tripId}/conflicts` | Retrieve trip conflicts |
| GET | `/api/v1/trips/{tripId}/analytics` | Retrieve trip analytics |

## 12. Leader controls

Mute and unmute participants:

| Method | Route |
|---|---|
| PUT | `/api/v1/trips/{tripId}/members/{userId}/mute` |
| DELETE | `/api/v1/trips/{tripId}/members/{userId}/mute` |

Remove a participant:

`DELETE /api/v1/trips/{tripId}/members/{userId}`

Transfer leadership:

`PUT /api/v1/trips/{tripId}/leader/{userId}`

Room lock:

| Method | Route |
|---|---|
| PUT | `/api/v1/trips/{tripId}/room/lock` |
| DELETE | `/api/v1/trips/{tripId}/room/lock` |

These actions are subject to the Leader and membership authorization rules implemented by the backend.

## 13. Venue catalog administration

Base path: `/api/v1/venues`

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/v1/venues` | Search venues by destination |
| GET | `/api/v1/venues/category` | Filter venues by category |
| GET | `/api/v1/venues/{id}` | Retrieve a venue |
| POST | `/api/v1/venues` | Create a venue |
| PUT | `/api/v1/venues/{id}` | Update a venue |
| PATCH | `/api/v1/venues/{id}/deactivate` | Deactivate a venue |
| PATCH | `/api/v1/venues/{id}/activate` | Activate a venue |
| POST | `/api/v1/venues/import` | Import a CSV dataset |

The import endpoint consumes `multipart/form-data`. Venue management write operations are restricted to company administrators by the security configuration.

## 14. WebSocket

Ticket request:

`POST /api/auth/ws-ticket?tripId={tripId}`

Connection:

`ws://localhost:8080/ws/trips/{tripId}?ticket={single-use-ticket}`

See [WEBSOCKET.md](WEBSOCKET.md) for connection flow, snapshots, events and reconnect considerations.

## 15. Error handling and verification

The backend uses HTTP status codes for request outcomes. Important cases include:

- `400` — invalid request or business rule violation
- `401` — authentication required or invalid credentials
- `403` — authenticated user lacks permission
- `404` — requested resource not found
- `409` — concurrent update conflict or duplicate/conflicting operation

Actual status codes depend on the individual controller and exception mapping.

This API inventory was generated from controller route annotations. It is not a substitute for endpoint-by-endpoint integration testing. Request and response examples should only be added after confirming the corresponding DTOs and runtime behavior.