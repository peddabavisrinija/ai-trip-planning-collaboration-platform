# AI Trip War Room

Collaborative group trip-planning backend built with Java 21, Spring Boot, PostgreSQL and WebSocket.

This is an independent project inspired by collaborative trip-planning products. It is not an official Airbnb product.

## Documentation

- [Project submission guide](docs/PROJECT_SUBMISSION_GUIDE.md)
- [Architecture](docs/ARCHITECTURE.md)
- [WebSocket protocol](docs/WEBSOCKET.md)
- [API documentation](docs/API.md)
- [PRD compliance tracker](docs/PRD-COMPLIANCE.md)

## Quick start

Requirements:
- JDK 21
- PostgreSQL

Configure `DB_PASSWORD` and `JWT_SECRET` in the environment before starting the backend.

Build:

```powershell
.\mvnw.cmd clean compile
```

Run tests:

```powershell
.\mvnw.cmd clean test
```

Start:

```powershell
.\mvnw.cmd spring-boot:run
```

See the submission guide for setup details, feature overview and the suggested demonstration sequence.

## Verification

The PRD compliance tracker distinguishes implemented features from features that have been verified with concrete test evidence. Do not treat compilation as proof of full acceptance.
