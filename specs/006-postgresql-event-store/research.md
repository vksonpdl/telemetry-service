# Research & Architectural Decisions: PostgreSQL Event Store

**Feature**: `006-postgresql-event-store`  
**Date**: 2026-12-12

## 1. Data Access Layer (`spring-boot-starter-jdbc` vs. Spring Data JPA)

- **Decision**: Use `spring-boot-starter-jdbc` (`JdbcTemplate` / `NamedParameterJdbcTemplate`), `org.postgresql:postgresql`, HikariCP (Spring Boot default), and Jackson `ObjectMapper` for `JSONB` serialization/deserialization.
- **Rationale**:
  - The service has a single table (`telemetry_events`) with PostgreSQL-specific `JSONB` operators (`@>`, `->>`), partial indexes, and SQL-level aggregations (`GROUP BY`, `COALESCE`, `NULLIF`, `BTRIM`, `LIMIT/OFFSET`).
  - `NamedParameterJdbcTemplate` avoids JPA/Hibernate entity-mapping overhead for `JSONB`, gives direct control over SQL queries and index usage, and keeps startup fast and dependencies minimal.
- **Alternatives considered**:
  - *Spring Data JPA / Hibernate*: Adds ORM proxy/dirty-checking overhead and requires custom Hibernate `UserType` / `JdbcTypeCode(SqlTypes.JSON)` configuration for `JSONB` containment queries (`@>`), with no relational join benefit for a single-table event store.

## 2. Schema & Index Migration Strategy

- **Decision**: Use `org.flywaydb:flyway-core` and `org.flywaydb:flyway-database-postgresql` with versioned SQL migrations in `src/main/resources/db/migration/V1__create_telemetry_events_table.sql`.
- **Rationale**:
  - Guarantees repeatable, idempotent schema and index creation on startup (`FR-004`) across clean and existing databases.
  - Supports PostgreSQL-native DDL (`JSONB`, `GIN`, partial B-tree indexes) directly in SQL without dialect translation surprises.
  - Disables cleanly when `telemetry.store.type=in-memory` (`spring.flyway.enabled` or conditional autoconfiguration).
- **Alternatives considered**:
  - *Spring `schema.sql` init*: Lacks version tracking and migration history for future schema evolutions.
  - *Liquibase*: More verbose XML/YAML syntax for PostgreSQL-specific `GIN` and partial indexes.

## 3. `EventStore` Abstraction & Store Selection

- **Decision**: Extract an `EventStore` interface in `com.example.telemetry.store` with all existing store contract methods plus optional `metadata` filtering (`getEventsSince(Instant since, String eventType, Map<String, String> metadataFilter)`). Configure `PostgresEventStore` with `@ConditionalOnProperty(name = "telemetry.store.type", havingValue = "postgres", matchIfMissing = true)` and `InMemoryEventStore` with `@ConditionalOnProperty(name = "telemetry.store.type", havingValue = "in-memory")`.
- **Rationale**:
  - Satisfies the clarified requirement to keep both implementations behind a common `EventStore` interface with PostgreSQL as the default (`FR-001`).
  - Allows unit tests and local Docker-free runs to use `InMemoryEventStore` explicitly when configured, while production and default runs use `PostgresEventStore`.
- **Alternatives considered**:
  - *Deleting `InMemoryEventStore`*: Rejected during `/speckit-clarify` in favor of retaining it behind `EventStore`.

## 4. PostgreSQL Schema & Indexing Strategy

- **Decision**: Store events in `telemetry_events` with `JSONB` `metadata` and targeted B-tree + `GIN` indexes:
  - Primary key on `event_id` (`VARCHAR(64)`) for single-event lookup (`findById`).
  - B-tree index on `recorded_at ASC` for time-windowed chronological queries.
  - Composite B-tree index on `(event_type, recorded_at ASC)` for filtered event listing.
  - Composite B-tree index on `(severity, recorded_at DESC)` for paginated `ERROR` queries in the dashboard.
  - Partial B-tree index on `(duration_ms DESC, recorded_at DESC) WHERE duration_ms IS NOT NULL` for top-5 slowest operations.
  - `GIN (metadata)` index on `JSONB` `metadata` for `metadata @> ?::jsonb` containment queries (`GET /api/v1/events?metadata=key=value`) and metadata querying.
- **Rationale**:
  - Directly covers every query and aggregation path in `FR-003` and `SC-002`/`SC-003` without full-table scans at 100k+ rows.
  - Standard `GIN (metadata)` supports `@>` containment as well as key-existence operators (`?`, `?&`, `?/`), offering broader future flexibility than `jsonb_path_ops`.
- **Alternatives considered**:
  - *Single B-tree on `recorded_at` only*: Would degrade `eventType`, `severity=ERROR`, `durationMs`, and `metadata` containment queries as table size grows.

## 5. `metadata` Query Parameter Parsing (`GET /api/v1/events`)

- **Decision**: Accept `@RequestParam(required = false) String metadata` on `GET /api/v1/events` in `key=value` format. Parse by splitting on the first `=`; reject missing `=`, empty key, or missing value with `IllegalArgumentException` (mapped by `GlobalExceptionHandler` to HTTP `400` `VALIDATION_ERROR`). Construct a single-entry `Map<String, String>` serialized to JSONB for `metadata @> CAST(:metadataFilter AS jsonb)`.
- **Rationale**:
  - Simple, unambiguous URL syntax (`?metadata=user=alice`, `?metadata=env=prod=v1` preserves `=` in value), leverages the `GIN` index via `@>`, and integrates cleanly with existing `GlobalExceptionHandler` validation rules.
- **Alternatives considered**:
  - *JSON string in query param*: Requires URL-encoding braces/quotes and is ergonomic overhead for callers.

## 6. Database Error Handling & Health Readiness

- **Decision**:
  - Add a `@ExceptionHandler(DataAccessException.class)` in `GlobalExceptionHandler` returning HTTP `503 Service Unavailable` with `ErrorResponse("STORAGE_UNAVAILABLE", "Telemetry storage is temporarily unavailable")`, recording `STORAGE_UNAVAILABLE` error metrics and structured `traceId`/`spanId` logs.
  - Rely on Spring Boot Actuator's `DataSourceHealthIndicator` (enabled automatically with `spring-boot-starter-actuator` + `JdbcTemplate`) so `/actuator/health` reports `DOWN` when PostgreSQL is unreachable.
  - Configure HikariCP connection timeout (`connection-timeout: 2000` ms default, configurable) so outages fail fast rather than hanging requests.
- **Rationale**:
  - Directly fulfills `FR-007` and keeps observability signals intact during database outages.
- **Alternatives considered**:
  - *Mapping to `500 INTERNAL_ERROR`*: Rejected during `/speckit-clarify` because `503` + `STORAGE_UNAVAILABLE` enables accurate client retries and readiness probes.

## 7. Automated Testing Strategy

- **Decision**:
  - Keep existing unit tests (`InMemoryEventStoreTest`, `EventIngestionServiceTest` mocked against `EventStore`, `EventControllerTest` via `@WebMvcTest`) runnable without Docker.
  - Add PostgreSQL integration tests using Testcontainers (`org.testcontainers:junit-jupiter`, `org.testcontainers:postgresql`) with `postgres:16-alpine` and `@Testcontainers(disabledWithoutDocker = true)`.
- **Rationale**:
  - Exercises real PostgreSQL `JSONB`, `GIN` index containment, Flyway migrations, concurrent writes, restart durability, `503 STORAGE_UNAVAILABLE`, and `/actuator/health` in CI/local Docker environments while never failing `mvn test` in Docker-less environments (`FR-006`, `SC-005`).
- **Alternatives considered**:
  - *H2 in PostgreSQL mode*: Does not support PostgreSQL `JSONB` `@>` or `GIN` indexes, giving false confidence.
