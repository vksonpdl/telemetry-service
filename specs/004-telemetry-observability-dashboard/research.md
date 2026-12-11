# Research & Architectural Decisions: Telemetry Observability Single Page Dashboard

**Feature**: `004-telemetry-observability-dashboard` | **Date**: 2026-12-11

## 1. Backend Storage & Query Optimization Strategy

- **Decision**: Implement single-pass time-windowed filtering and aggregation directly in `InMemoryEventStore` using `Instant` cutoff comparison against `TelemetryEvent.recordedAt`.
- **Rationale**: `telemetry-service` currently persists events in `InMemoryEventStore` (`ConcurrentLinkedDeque<TelemetryEvent>` and `ConcurrentHashMap<String, TelemetryEvent>`), not a relational database. In JVM memory, scanning and aggregating 50,000 `TelemetryEvent` instances in a single pass completes in under 10ms—well below the 300ms end-to-end budget—while avoiding write-path lock contention or premature database migration.
- **Alternatives Considered**:
  - *Adding H2/PostgreSQL + JPA*: Rejected because the service architecture is intentionally an in-memory store with zero external DB dependencies, and introducing a database would violate simplicity without solving a real bottleneck at 50k events.
  - *Maintaining separate pre-sorted `ConcurrentSkipListSet` indexes for every window*: Rejected because rolling windows (`1h`, `1d`, `10d`, `30d`) continuously shift their cutoff timestamp, and single-pass filtering over 50k items is already O(N) in ~5ms.

## 2. `GET /api/v1/events` Query Contract & Backward Compatibility

- **Decision**: Extend `GET /api/v1/events` with optional query parameters `period` (`1h`, `1d`, `10d`, `30d`), `since` (ISO-8601 timestamp), `view` (`dashboard`), and `page` (0-based integer, default `0`).
  - When `view` is omitted: return `List<TelemetryEvent>` (preserving 100% backward compatibility), optionally filtered by `eventType`, `period`, or `since`.
  - When `view=dashboard`: return `DashboardResponse` containing `topUsers` (top 5), `slowestEvents` (top 5), and `errors` (paginated 5-item slice). If neither `period` nor `since` is supplied in dashboard mode, default `period` to `1d`.
  - Reject invalid `period`, malformed `since`, negative `page`, or mutually exclusive `period` + `since` combinations with `400 Bad Request` and `ErrorResponse` (`VALIDATION_ERROR`).
- **Rationale**: Keeps the existing endpoint URL (`/api/v1/events`), supports both raw filtered queries and single-round-trip dashboard loading, and adheres strictly to Constitution Principle II (`errorCode` / `errorMessage`).
- **Alternatives Considered**:
  - *Separate `/api/v1/events/dashboard` endpoint*: Rejected because Issue #2 explicitly specifies enhancing `GET /api/v1/events` (e.g., via `?view=dashboard`) with backward compatibility when called without query parameters.

## 3. Same-Origin Static SPA Architecture

- **Decision**: Serve a self-contained, zero-dependency static SPA from `src/main/resources/static/` (`index.html`, `styles.css`, `app.js`) at `http://localhost:8080/`.
- **Rationale**: Spring Boot Web automatically serves `src/main/resources/static/index.html` at `/`. Using vanilla HTML5/CSS3/ES6+ without external CDN scripts or a Node.js build pipeline ensures deterministic Maven builds, zero CORS configuration, and reliable rendering in offline or sandboxed environments.
- **Alternatives Considered**:
  - *React/Vite frontend with separate build step*: Rejected because it adds Node/npm build complexity to a pure Java/Maven repository without proportional value for a single-page observability view.
  - *CDN-hosted Chart.js / Tailwind*: Rejected because external network dependencies can fail in air-gapped or sandboxed environments. Pure CSS proportional bars and clean grid tables render deterministically offline.

## 4. Missing Metadata & Tie-Breaking Semantics

- **Decision**:
  - `topUsers`: Extract `metadata.get("user")` as a trimmed string; if `metadata` is null, `"user"` is missing/null, or blank, group under `"Anonymous / Unknown"`. Break count ties deterministically by `user` ascending.
  - `slowestEvents`: Include only events where `durationMs != null`. Sort by `durationMs` descending, breaking ties by `recordedAt` descending.
  - `errors`: Filter `severity == Severity.ERROR`, sort by `recordedAt` descending, paginate at fixed `size = 5`. If `page` exceeds `totalPages - 1` (when `totalElements > 0`), return an empty `content` list with accurate `totalElements` and `totalPages`.
- **Rationale**: Deterministic ordering prevents UI jitter across refreshes and ensures repeatable unit/integration tests.
