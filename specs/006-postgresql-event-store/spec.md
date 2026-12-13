# Feature Specification: PostgreSQL Event Store

**Feature Branch**: `006-postgresql-event-store`

**Created**: 2026-12-12

**Status**: Draft

**Input**: User description: "#1) replace InMemoryEventStore with PostgreSQL (JSONB + indexes)"

## Clarifications

### Session 2026-12-12

- Q: Should `InMemoryEventStore` be completely removed in favor of PostgreSQL, or retained behind an optional configuration profile? → A: Keep both behind a common `EventStore` interface, with PostgreSQL as the default.
- Q: What HTTP status and error code should the API return when PostgreSQL is unreachable or times out, and should readiness health report `DOWN`? → A: Return HTTP `503` with `errorCode: "STORAGE_UNAVAILABLE"` and report `/actuator/health` as `DOWN`.
- Q: Are any new REST API query parameters for filtering by `metadata` in scope, or is `JSONB` metadata querying limited to internal aggregations and index readiness? → A: Add an optional `metadata` filter query parameter (e.g., `key=value`) to `GET /api/v1/events`.
- Q: How should PostgreSQL integration tests execute during local Maven builds if Docker is unavailable in the developer or CI environment? → A: Use Testcontainers (Docker) for PostgreSQL integration tests; keep unit tests runnable without Docker (and skip/separate Docker tests when unavailable).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Durable Event Persistence Across Restarts (Priority: P1)

As a platform operator or service consumer, I want ingested telemetry events to be durably persisted in PostgreSQL rather than held only in volatile memory, so that no telemetry history is lost when the service restarts, scales, or redeploys.

**Why this priority**: Replacing volatile in-memory storage with durable persistence is the core purpose of this feature. Without durability, all other query and dashboard capabilities lose their data on every restart.

**Independent Test**: Can be fully tested by ingesting telemetry events, restarting the service (or opening a fresh application context against the same database), and verifying that event lookup by ID, event listing, summary counts, and dashboard projections return the previously ingested events.

**Acceptance Scenarios**:

1. **Given** the telemetry service is running and connected to PostgreSQL, **When** a client ingests a valid telemetry event, **Then** the event (including its ID, type, source service, severity, optional duration, metadata, trace ID, and timestamp) is durably persisted and immediately available for retrieval.
2. **Given** telemetry events have been ingested before a service shutdown, **When** the service restarts and reconnects to the database, **Then** all previously ingested events, total counts, and type/severity summaries remain intact and queryable.

---

### User Story 2 - Indexed Querying on Core Fields and JSONB Metadata (Priority: P2)

As an API consumer or dashboard user, I want event lookups, filtered event lists, summary aggregations, and dashboard projections (including metadata-derived user counts) to execute efficiently using database indexes, so that query latency stays predictable as event volume grows.

**Why this priority**: Telemetry stores grow rapidly. Storing structured metadata in JSONB without appropriate relational and JSONB indexes would cause full-table scans and degrade dashboard and retrieval performance.

**Independent Test**: Can be fully tested by populating the store with a mix of event types, severities, timestamps, durations, and metadata payloads (including missing/blank `user` keys) and verifying that all retrieval, summary, and dashboard endpoints return exact expected results and ordering.

**Acceptance Scenarios**:

1. **Given** a store containing events across multiple types, severities, metadata payloads, and timestamps, **When** a client queries `GET /api/v1/events` filtered by `eventType`, `period`, `since`, or optional `metadata` (`key=value` containment), **Then** only matching events are returned in chronological order (`recordedAt` ascending).
2. **Given** a store containing events with and without `metadata.user` and `durationMs`, **When** a client requests the dashboard summary for a time window and error page, **Then** the top 5 users (defaulting missing/blank `user` to `"Anonymous / Unknown"`), top 5 slowest operations, and 5-item paginated `ERROR` events are returned accurately.
3. **Given** a large dataset of persisted events, **When** queries filter by `eventId`, `recordedAt`, `eventType`, `severity`, `durationMs`, or `metadata`, **Then** the database schema provides targeted indexes (including JSONB indexing) to avoid full-table scans on primary access paths.

---

### User Story 3 - Resilient Error Handling & Configuration Portability (Priority: P3)

As a site reliability engineer, I want database connection settings to be externally configurable and storage failures to be handled gracefully with standardized error responses and preserved observability, so that the service operates reliably across local, test, and production environments.

**Why this priority**: Production readiness requires environment-specific configuration without hardcoded credentials, as well as deterministic error contracts and intact telemetry when the database experiences transient issues.

**Independent Test**: Can be fully tested by configuring connection properties externally and simulating a storage failure or invalid lookup, verifying that standardized JSON error responses (`errorCode` and `errorMessage`) are returned and metrics/logs remain functional.

**Acceptance Scenarios**:

1. **Given** database connection settings are supplied via configuration or environment variables, **When** the service starts, **Then** it connects to the configured PostgreSQL instance and initializes/migrates the required table and indexes automatically.
2. **Given** a client requests an event ID that does not exist in PostgreSQL, **When** the lookup completes, **Then** the service returns the standard not-found JSON error payload containing `errorCode` and `errorMessage`.
3. **Given** the PostgreSQL database is temporarily unreachable or times out, **When** a client attempts to ingest or query events, **Then** the service returns HTTP `503` with a standardized JSON error payload (`errorCode: "STORAGE_UNAVAILABLE"` and `errorMessage`), reports `/actuator/health` as `DOWN`, and records error metrics and structured logs with `traceId` and `spanId`.

---

### Edge Cases

- **Missing or blank `user` in JSONB metadata**: Events with `null` metadata, empty metadata `{}`, missing `user` key, or whitespace-only `user` value MUST be grouped under `"Anonymous / Unknown"` in top-user aggregations.
- **Empty database or empty time window**: Summary returns `totalEvents: 0` and empty `byEventType`; event list returns `[]`; dashboard returns empty `topUsers`, empty `slowestEvents`, and `errors` with `totalElements: 0` and `totalPages: 0`.
- **Concurrent ingestion**: Simultaneous event ingestion requests MUST NOT drop events, produce duplicate `eventId` collisions, or cause inconsistent summary counts.
- **Out-of-range error page**: Requesting a valid `page >= 0` beyond available error pages returns an empty `content` list while preserving accurate `totalElements` and `totalPages`.
- **Schema initialization on clean vs. existing database**: Starting the service against an empty database creates the schema and indexes cleanly; restarting against an already-initialized database succeeds idempotently without data loss.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The system MUST introduce a common `EventStore` abstraction and configure the PostgreSQL-backed implementation as the active default store, while retaining `InMemoryEventStore` as an opt-in/non-default implementation behind that interface.
- **FR-002**: The system MUST persist every `TelemetryEvent` attribute: `eventId` (unique identifier), `eventType`, `sourceService`, `severity`, `durationMs` (nullable), `metadata` (stored as PostgreSQL `JSONB`), `traceId`, and `recordedAt` (timestamp).
- **FR-003**: The system MUST define PostgreSQL indexes covering primary query and aggregation patterns, including:
  - Unique index / primary key on `eventId` for O(1)/indexed single-event lookup.
  - Indexes supporting filtering and ordering by `recordedAt`, `eventType`, `severity`, and `durationMs` (e.g., composite or targeted B-tree indexes for time-windowed type, severity, and slowest-operation queries).
  - A `GIN` index (or targeted expression/GIN index) on the `JSONB` `metadata` column to support efficient metadata querying and `metadata->>'user'` extraction/aggregation.
- **FR-004**: The system MUST automatically manage schema and index creation in a repeatable, idempotent manner on startup so no manual database setup scripts are required.
- **FR-005**: The system MUST preserve full behavioral parity with the existing store contract across all service operations:
  - `record(event)`: atomically persists the event.
  - `getAllEvents()` / `getEventsByType(eventType)` / `getEventsSince(since, eventType)` (with optional `metadata` `key=value` filter): returns matching events in chronological order (`recordedAt` ascending).
- **FR-009**: `GET /api/v1/events` MUST support an optional `metadata` query parameter (`key=value` format) that filters persisted events by `JSONB` containment (leveraging the `GIN` index) and combines with existing `eventType`, `period`, and `since` filters; malformed `metadata` filter syntax MUST return the standard JSON validation error (`errorCode` and `errorMessage`).
  - `findById(eventId)`: returns the matching event or empty if not found.
  - `getTotalEvents()` and `getSummarySnapshot()`: returns accurate total count and counts grouped by `eventType` and `severity`.
  - `getDashboardSummary(since, periodLabel, page)`: returns top 5 users (with `"Anonymous / Unknown"` fallback, ordered by count descending then user ascending), top 5 slowest events with non-null `durationMs` (ordered by `durationMs` descending then `recordedAt` descending), and 5-item paginated `ERROR` events (ordered by `recordedAt` descending).
- **FR-006**: The system MUST externalize PostgreSQL connection configuration (URL, credentials, pool/timeout settings) and support Testcontainers (Docker) for PostgreSQL integration tests without requiring a manually provisioned external database, while keeping unit tests runnable without Docker (skipping or isolating Docker-dependent integration tests when Docker is unavailable).
- **FR-007**: The system MUST handle database errors (connection loss, timeouts, query failures) gracefully by returning HTTP `503` with a standardized JSON error response (`errorCode: "STORAGE_UNAVAILABLE"` and `errorMessage`) via the global exception handler, reporting `/actuator/health` as `DOWN`, while keeping observability (Actuator, Micrometer Tracing, Prometheus metrics, structured `traceId`/`spanId` logs) operational.
- **FR-008**: The system MUST update `README.md` to document the PostgreSQL storage architecture, configuration properties, and local/test database setup in accordance with project governance.

### Key Entities

- **Telemetry Event Record**: Persistent representation of an ingested telemetry event, storing scalar attributes (`event_id`, `event_type`, `source_service`, `severity`, `duration_ms`, `trace_id`, `recorded_at`) alongside semi-structured `metadata` (`JSONB`).
- **Event Metadata (`JSONB`)**: Arbitrary key-value map attached to an event; supports dynamic attributes without schema migrations, with `user` serving as the key for top-user dashboard aggregations.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of ingested telemetry events remain retrievable via single-event lookup, filtered list, summary, and dashboard endpoints after a full application restart.
- **SC-002**: Single-event lookup by `eventId` completes in under 50 ms at p95 for a dataset of 100,000+ events.
- **SC-003**: Time-windowed event queries and dashboard aggregations complete in under 200 ms at p95 for a dataset of 100,000+ events using database indexes.
- **SC-004**: Concurrent ingestion of 100+ events per second completes with zero lost events and exact consistency between `totalEvents` and `byEventType` summary counts.
- **SC-005**: All unit tests pass without Docker, and all PostgreSQL integration tests (controller, service, store, `JSONB`/index queries, and observability resilience) pass against Testcontainers PostgreSQL with zero unintended REST contract regressions.

## Assumptions

- Target deployment environments provide a PostgreSQL 14+ (or compatible) instance; automated tests can run against an ephemeral PostgreSQL instance (e.g., Testcontainers) or configured test database.
- No data migration from `InMemoryEventStore` is required because in-memory data is inherently ephemeral and lost on shutdown.
- Existing REST API endpoints, validation rules, error payload structure (`errorCode`, `errorMessage`), and observability stack (Actuator, Micrometer Tracing with OpenTelemetry bridge, Prometheus, no OTLP export) remain unchanged, except for adding the optional `metadata` (`key=value`) filter parameter to `GET /api/v1/events`.
- Data retention, partitioning, and archival policies for long-term PostgreSQL storage growth are out of scope for this specification and may be addressed in a future feature.
