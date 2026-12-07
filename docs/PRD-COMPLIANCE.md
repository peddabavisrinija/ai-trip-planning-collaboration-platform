# PRD Compliance Tracker
## AI Trip War Room

Status definitions:
- Verified: implementation and relevant test evidence are available.
- Implemented but unverified: implementation exists, but required evidence is incomplete.
- In progress: partially implemented.
- Pending: no sufficient implementation evidence.

This tracker is deliberately conservative. Compilation alone does not establish functional compliance.

| PRD area | Requirement | Current status | Evidence / remaining work |
|---|---|---|---|
| Epic 1 | Create collaborative trip rooms | Verified | Trip creation exercised through REST |
| Epic 1 | Invite codes and joining | Verified | Trip creation and joining exercised |
| Epic 1 | Viewer and Planner roles | Implemented but unverified | Role model exists; complete Viewer permission matrix pending |
| Epic 1 | Participant capacity | Implemented but unverified | Capacity enforcement implemented; final boundary tests pending |
| Epic 1 | Item lifecycle Drafting/Voting/Locked | Implemented but unverified | Lifecycle and voting services exist; consolidated acceptance tests pending |
| Epic 1 | Drag/drop-equivalent itinerary reordering | Verified | Position changes and ordering exercised |
| Epic 1 | Optimistic concurrency and stale move rejection | Verified | Concurrent move test returned success for one request and HTTP 409 for the stale request |
| Epic 1 | Persistent group chat | Verified | Database-backed message and live two-client delivery exercised |
| Epic 1 | Typing indicators | Implemented but unverified | WebSocket typing handler exists; final multi-client verification pending |
| Epic 1 | Emoji reactions | Implemented but unverified | Persistence and authorization code exists; final runtime checks pending |
| Epic 1 | Presence and connection tracking | Verified | Presence snapshot and participant connections exercised |
| Epic 1 | Reconnect and full state resynchronization | Implemented but unverified | Fresh connection snapshot exercised; lost-event recovery after disconnect needs final test |
| Epic 1 | Leader mute controls | Verified | Muted participant's chat request rejected |
| Epic 1 | Leader participant removal | Verified | Membership deletion and targeted WebSocket closure exercised |
| Epic 1 | Leadership transfer | Verified | Manual transfer and database role changes exercised |
| Epic 1 | Automatic Leader disconnect handling | Verified | Grace period, reconnect cancellation, no-candidate fallback and transfer event exercised |
| Epic 1 | Room lock controls | Implemented but unverified | Previously exercised; reconstructed service needs a final regression check |
| Epic 2 | Hard budget ceiling filtering | Implemented but unverified | Concierge and recommendation filtering implemented; final dataset tests pending |
| Epic 2 | All attending travelers' dietary constraints | Implemented but unverified | Group dietary aggregation implemented; final acceptance tests pending |
| Epic 2 | Venue opening hours and buffer | Implemented but unverified | Same-day hours filtering implemented; overnight hours are not supported |
| Epic 2 | Default anchored radius | Implemented but unverified | Default 2 km and configurable radius implemented |
| Epic 2 | 40/30/30 ranking | Implemented but unverified | Configurable proximity, quality and budget-headroom scoring implemented |
| Epic 2 | Destination-authored metadata | Implemented but unverified | Goa is the authored demo destination and metadata validation is implemented. Full dataset coverage against every PRD constraint still needs evidence |
| Epic 2 | Conflict detection | Implemented but unverified | Conflict service/controller exist; final latency and overlap tests pending |
| Epic 2 | AI Concierge grounded answers | Implemented but unverified | PostgreSQL venue retrieval, hard filters and citations exist |
| Epic 2 | RAG document retrieval | Verified | Runtime upload, PostgreSQL storage, chunk retrieval, Concierge response and source citation exercised. Retrieval is lexical, not vector-based |
| Epic 2 | AI answer generation | Implemented but unverified | Optional external provider integration and deterministic fallback compile; live provider call not verified |
| Epic 2 | AI citation correctness | Implemented but unverified | Allowed source IDs checked; support for every factual claim needs stronger validation |
| Epic 2 | Timed voting and tally | Implemented but unverified | Scheduled vote resolution and tie handling implemented; final acceptance tests pending |
| Epic 3 | Current and past trip dashboard | Implemented but unverified | Date filtering corrected and compiled; runtime API verification pending |
| Epic 3 | Preference profile | Implemented but unverified | User preference endpoints and storage exist |
| Epic 3 | Quick rejoin | Implemented but unverified | Dashboard trip ID and authenticated WebSocket ticket flow exist |
| Epic 3 | Hybrid recommendations | Implemented but unverified | Venue ranking and group interaction feedback implemented |
| Epic 3 | Analytics event persistence | Implemented but unverified | Session, presence, question and recommendation events implemented |
| Epic 3 | Analytics reconciliation | In progress | Reconciliation against event log needs final verification |
| Epic 3 | Authenticated venue dataset upload | Implemented but unverified | Admin CSV import implementation compiles; runtime import tests pending |
| Architecture | REST API layer | Implemented but unverified | Controllers exist; complete API acceptance verification pending |
| Architecture | Real-time sync gateway | Implemented but unverified | WebSocket handler, event hub and snapshots exist |
| Architecture | AI Concierge engine | Implemented but unverified | Database retrieval and optional LLM generation; full RAG remains open |
| Architecture | PostgreSQL persistence | Implemented but unverified | PostgreSQL/JPA is the selected stack; final schema review pending |
| Security | JWT access token lifetime | Implemented but unverified | 1-hour access token configuration |
| Security | Refresh-token rotation and revocation | Implemented but unverified | Implementation compiles; full rotation/reuse/expiry tests pending |
| Security | WebSocket authentication | Verified | Single-use ticket connection exercised |
| Security | Role and membership authorization | Implemented but unverified | Several Leader/Planner restrictions exercised; full role matrix pending |
| Quality | Automated tests | Verified | Latest clean test run: 93 tests, 0 failures, 0 errors, 0 skipped |
| Quality | Performance targets | Pending | P95 API, AI, sync drift and WebSocket fanout measurements required |
| Documentation | Setup and submission guide | Implemented | PROJECT_SUBMISSION_GUIDE.md created |
| Documentation | Architecture and WebSocket documentation | Implemented | ARCHITECTURE.md and WEBSOCKET.md are present |
| Documentation | Reproducible demo and deviations | In progress | Demo sequence documented; final evidence and measured results pending |

## Important known gaps

1. Full document-based RAG with chunk retrieval and embeddings is not established.
2. Only Goa destination metadata is present.
3. The Venue entity currently requires non-null coordinates, limiting the missing-coordinate dataset scenario.
4. AI provider runtime behavior and factual citation support need verification.
5. Dashboard, analytics reconciliation, CSV import and refresh-token flows need final runtime verification.
6. Performance targets must be measured, not assumed.
7. No completed frontend has been established; the project is currently being prepared as a backend-focused implementation.

## Final verification policy

Do not change a requirement to Verified merely because:
- the project compiles;
- a class or endpoint exists;
- a test was planned;
- a response was mocked.

Attach concrete implementation and test evidence to every Verified status.
## Latest final-build evidence — 7 December 2026

- Latest command: .\mvnw.cmd clean test
- Result: 93 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS.
- Executable JAR: 	target/trip-planner-0.0.1-SNAPSHOT.jar.
- JAR startup reached PostgreSQL successfully. The first attempt encountered port 8080 already occupied by an older Trip Planner process.
- After resolving the port conflict, login succeeded against the running application.
- Authenticated GET /api/auth/me returned the expected authenticated-user response.
- RAG upload and retrieval were previously exercised end-to-end, including a returned knowledge-document citation.

These results do not establish that every PRD acceptance criterion is verified.

## Remaining acceptance evidence

1. Verify the Goa venue dataset covers every required hard-constraint scenario, including budget breach, restrictive hours, dietary compatibility and missing/invalid coordinates.
2. Verify the full Viewer/Planner/Leader permission matrix and participant-capacity boundary.
3. Verify missed-event recovery after an actual WebSocket disconnect and reconnect.
4. Verify voting, reactions, typing indicators and room-lock regression behavior.
5. Verify dashboard and analytics reconciliation against persisted events.
6. Verify refresh-token rotation, revocation, expiry and reuse rejection.
7. Measure the PRD performance targets: API latency, AI response time, synchronization drift and WebSocket fanout.
8. Rehearse the documented end-to-end backend demonstration.

