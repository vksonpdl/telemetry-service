# Quickstart & Validation Guide: PostgreSQL Event Store

**Feature**: `006-postgresql-event-store`  
**Date**: 2026-12-12

## Prerequisites

- **Java 17** and **Maven 3.9+** (or `./mvnw`)
- **Docker** (for Testcontainers integration tests or local PostgreSQL container)
- *Optional*: An external PostgreSQL 14+ instance if running the application directly without Docker Compose

## Configuration Properties

| Environment Variable | Default | Description |
|----------------------|---------|-------------|
| `TELEMETRY_STORE_TYPE` | `postgres` | Active store implementation (`postgres` or `in-memory`) |
| `SPRING_DATASOURCE_URL` | None (required) | PostgreSQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | None (required) | Database username |
| `SPRING_DATASOURCE_PASSWORD` | None (required) | Database password |
| `SPRING_DATASOURCE_HIKARI_CONNECTION_TIMEOUT` | `2000` | Connection acquisition timeout (ms) |

## Validation Steps

### 1. Run Unit & Integration Tests

```powershell
# Runs unit tests (no Docker required) and Testcontainers PostgreSQL integration tests (when Docker is available)
mvn test
```

Expected: All unit tests pass; when Docker is running, Testcontainers starts PostgreSQL, runs Flyway migrations, verifies `JSONB` + `GIN` index queries, concurrency, restart durability, `503 STORAGE_UNAVAILABLE`, and `/actuator/health`.

### 2. Start PostgreSQL & Run the Service Locally

```powershell
docker run --name telemetry-pg -e POSTGRES_DB=telemetry -e POSTGRES_USER=telemetry -e POSTGRES_PASSWORD=telemetry -p 5432:5432 -d postgres:16-alpine
mvn spring-boot:run
```

### 3. Verify End-to-End Persistence, JSONB Filtering, & Restart Durability

1. **Ingest an event with metadata**:
   ```powershell
   curl.exe -s -X POST http://localhost:8080/api/v1/events -H "Content-Type: application/json" -d "{\"eventType\":\"USER_LOGIN\",\"sourceService\":\"auth-api\",\"severity\":\"INFO\",\"durationMs\":42,\"metadata\":{\"user\":\"alice\",\"region\":\"us-east\"}}"
   ```
   Expected: `202 Accepted` with `eventId`, `traceId`, `status: "ACCEPTED"`, `recordedAt`.
2. **Filter by `metadata` (`key=value`)**:
   ```powershell
   curl.exe -s "http://localhost:8080/api/v1/events?metadata=user=alice"
   ```
   Expected: `200 OK` containing the ingested event.
3. **Verify restart durability**: Stop `mvn spring-boot:run`, start it again against the same PostgreSQL container, and query `GET /api/v1/events/{eventId}` and `GET /api/v1/events/summary`.
   Expected: Previously ingested events and counts remain intact.
4. **Verify DB outage handling**: Stop `telemetry-pg` (`docker stop telemetry-pg`), then query `GET /api/v1/events/summary` and `GET /actuator/health`.
   Expected: API returns `503 Service Unavailable` with `errorCode: "STORAGE_UNAVAILABLE"`, and `/actuator/health` reports `DOWN`.

For full schema and API contract details, see [data-model.md](./data-model.md) and [contracts/events-api.md](./contracts/events-api.md).
