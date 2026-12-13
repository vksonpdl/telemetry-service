# Tasks: PostgreSQL Event Store

**Input**: Design documents from `/specs/006-postgresql-event-store/`  
**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/events-api.md](./contracts/events-api.md), [quickstart.md](./quickstart.md)

**Tests**: Included per Constitution Principles (JUnit 5 functional, JSON error contract, observability, and Testcontainers PostgreSQL integration tests).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Add PostgreSQL, JDBC, Flyway, and Testcontainers dependencies and externalized datasource configuration.

- [X] T001 Add `spring-boot-starter-jdbc`, `org.postgresql:postgresql`, `org.flywaydb:flyway-core`, `org.flywaydb:flyway-database-postgresql`, `org.testcontainers:junit-jupiter`, and `org.testcontainers:postgresql` dependencies to `pom.xml`
- [X] T002 [P] Configure externalized PostgreSQL datasource, HikariCP (`connection-timeout: 2000`), Flyway, and `telemetry.store.type` (`postgres` default) in `src/main/resources/application.yml`
- [X] T003 [P] Create unit-test configuration with `telemetry.store.type=in-memory` and Flyway/DataSource autoconfiguration disabled for Docker-free unit runs in `src/test/resources/application-test.yml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Extract the `EventStore` abstraction, create the Flyway schema + index migration, and wire `EventIngestionService` to `EventStore`.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T004 Create Flyway migration defining `telemetry_events` (`event_id VARCHAR(64) PRIMARY KEY`, `event_type VARCHAR(255) NOT NULL`, `source_service VARCHAR(255) NOT NULL`, `severity VARCHAR(16) NOT NULL CHECK (severity IN ('INFO', 'WARN', 'ERROR'))`, `duration_ms BIGINT CHECK (duration_ms IS NULL OR duration_ms >= 0)`, `metadata JSONB NOT NULL DEFAULT '{}'::jsonb`, `trace_id VARCHAR(64) NOT NULL`, `recorded_at TIMESTAMPTZ NOT NULL`) and all B-tree, partial, and `GIN (metadata)` indexes in `src/main/resources/db/migration/V1__create_telemetry_events_table.sql`
- [X] T005 [P] Extract `EventStore` interface (`record`, `getAllEvents`, `getEventsByType`, `getEventsSince`, `findById`, `getTotalEvents`, `getSummarySnapshot`, `getDashboardSummary`) in `src/main/java/com/example/telemetry/store/EventStore.java`
- [X] T006 Refactor `InMemoryEventStore` to implement `EventStore` with `@ConditionalOnProperty(name = "telemetry.store.type", havingValue = "in-memory")` in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T007 Update `EventIngestionService` to depend on `EventStore` instead of `InMemoryEventStore` in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T008 Update `EventIngestionServiceTest` to target the `EventStore` interface in `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`

**Checkpoint**: Foundation ready — `mvn test` passes without Docker using `InMemoryEventStore`, and Flyway DDL is ready for PostgreSQL.

---

## Phase 3: User Story 1 - Durable Event Persistence Across Restarts (Priority: P1) 🎯 MVP

**Goal**: Persist ingested `TelemetryEvent` records durably in PostgreSQL and retrieve them by ID, list, and summary counts across application restarts.

**Independent Test**: Ingest events via `PostgresEventStore` / REST API against Testcontainers PostgreSQL, open a fresh Spring context or store instance against the same database, and verify `findById`, `getAllEvents`, `getTotalEvents`, and `getSummarySnapshot` return all previously ingested events.

### Tests for User Story 1

- [X] T009 [P] [US1] Create Testcontainers PostgreSQL integration test scaffolding (`@Testcontainers(disabledWithoutDocker = true)` with `postgres:16-alpine`) and add tests for `record`, `findById`, `getAllEvents`, `getTotalEvents`, `getSummarySnapshot`, concurrent ingestion, and restart durability in `src/test/java/com/example/telemetry/store/PostgresEventStoreIntegrationTest.java`

### Implementation for User Story 1

- [X] T010 [US1] Implement `PostgresEventStore` (`@ConditionalOnProperty(name = "telemetry.store.type", havingValue = "postgres", matchIfMissing = true)`) with `NamedParameterJdbcTemplate`, Jackson `ObjectMapper` `JSONB` serialization/deserialization, `record`, `findById`, `getAllEvents`, `getTotalEvents`, and `getSummarySnapshot` in `src/main/java/com/example/telemetry/store/PostgresEventStore.java`

**Checkpoint**: User Story 1 is functional and independently testable against Testcontainers PostgreSQL (MVP complete).

---

## Phase 4: User Story 2 - Indexed Querying on Core Fields and JSONB Metadata (Priority: P2)

**Goal**: Implement indexed PostgreSQL queries for `eventType`/`since` filtering, `JSONB` `metadata=key=value` containment filtering (`GIN` index), and dashboard aggregations (top 5 users with `"Anonymous / Unknown"` fallback, top 5 slowest operations, and 5-item paginated `ERROR` log).

**Independent Test**: Populate PostgreSQL with mixed event types, severities, durations, timestamps, and `metadata` payloads (including null/empty/blank `user` keys); verify `GET /api/v1/events` (with `eventType`, `period`, `since`, and `metadata=key=value`), malformed `metadata` `400 VALIDATION_ERROR`, and `GET /api/v1/events?view=dashboard` return exact ordered results.

### Tests for User Story 2

- [X] T011 [P] [US2] Add PostgreSQL integration tests for `getEventsByType`, `getEventsSince`, `JSONB` `metadata` containment filtering, and `getDashboardSummary` (top 5 users, `"Anonymous / Unknown"` fallback, top 5 slowest, 5-item error pagination, out-of-range page) in `src/test/java/com/example/telemetry/store/PostgresEventStoreIntegrationTest.java`
- [X] T012 [P] [US2] Add controller unit tests for `GET /api/v1/events?metadata=key=value` and malformed `metadata` filter returning `400 VALIDATION_ERROR` in `src/test/java/com/example/telemetry/controller/EventControllerTest.java`

### Implementation for User Story 2

- [X] T013 [US2] Implement `getEventsByType`, `getEventsSince` (with `metadata @> CAST(:metadataFilter AS jsonb)`), and SQL-backed `getDashboardSummary` in `src/main/java/com/example/telemetry/store/PostgresEventStore.java`
- [X] T014 [P] [US2] Add `metadataFilter` support to `InMemoryEventStore` for `EventStore` interface parity in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T015 [US2] Add `metadata` `key=value` parsing, validation (`IllegalArgumentException` on missing `=`, blank key, or empty value), and pass-through to `EventStore` in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T016 [US2] Add optional `@RequestParam(required = false) String metadata` query parameter to `GET /api/v1/events` in `src/main/java/com/example/telemetry/controller/EventController.java`

**Checkpoint**: User Stories 1 AND 2 both work independently and pass unit and PostgreSQL integration tests.

---

## Phase 5: User Story 3 - Resilient Error Handling & Configuration Portability (Priority: P3)

**Goal**: Handle database outages/timeouts gracefully with HTTP `503` (`STORAGE_UNAVAILABLE`), `/actuator/health` `DOWN` reporting, and preserved Micrometer metrics + structured `traceId`/`spanId` logs.

**Independent Test**: Simulate a `DataAccessException` / stopped PostgreSQL container and verify REST endpoints return `503` with `{errorCode: "STORAGE_UNAVAILABLE", errorMessage: "..."}`, error metrics/logs are recorded, and `/actuator/health` reports `DOWN`.

### Tests for User Story 3

- [X] T017 [P] [US3] Add controller/exception-handler unit tests verifying `DataAccessException` returns HTTP `503` with `errorCode: "STORAGE_UNAVAILABLE"` and records error metrics in `src/test/java/com/example/telemetry/controller/EventControllerTest.java`
- [X] T018 [P] [US3] Add full-stack Testcontainers integration test verifying `/actuator/health` reports `UP` when PostgreSQL is reachable and `503` `DOWN` / `STORAGE_UNAVAILABLE` when PostgreSQL is stopped in `src/test/java/com/example/telemetry/TelemetryPostgreSqlIntegrationTest.java`

### Implementation for User Story 3

- [X] T019 [US3] Add `@ExceptionHandler(DataAccessException.class)` returning HTTP `503` with `errorCode: "STORAGE_UNAVAILABLE"` and recording `STORAGE_UNAVAILABLE` error metrics and structured logs in `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java`

**Checkpoint**: All user stories (P1, P2, P3) are independently functional and verified.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Documentation alignment per Constitution and final end-to-end validation.

- [X] T020 [P] Update `README.md` with PostgreSQL + `JSONB` + Flyway architecture, configuration environment variables (`TELEMETRY_STORE_TYPE`, `SPRING_DATASOURCE_*`), `metadata=key=value` query parameter, `503 STORAGE_UNAVAILABLE` contract, and Docker/Testcontainers test instructions
- [X] T021 Run `mvn test` and quickstart validation scenarios in `specs/006-postgresql-event-store/quickstart.md` to verify all unit and integration tests pass

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately.
- **Foundational (Phase 2)**: Depends on Setup (`T001`–`T003`) — BLOCKS all user stories.
- **User Story 1 (Phase 3)**: Depends on Foundational (`T004`–`T008`).
- **User Story 2 (Phase 4)**: Depends on Foundational (`T004`–`T008`) and `PostgresEventStore` base from US1 (`T010`).
- **User Story 3 (Phase 5)**: Depends on Foundational (`T004`–`T008`); `T019` can be implemented in parallel with US1/US2.
- **Polish (Phase 6)**: Depends on all user stories (`T009`–`T019`).

### Parallel Opportunities

- **Phase 1**: `T002` and `T003` can run in parallel after `T001`.
- **Phase 2**: `T004` and `T005` can run in parallel.
- **Phase 4**: `T011`, `T012`, and `T014` can run in parallel before/alongside `T013`–`T016`.
- **Phase 5**: `T017` and `T018` can run in parallel with `T019` (different files).
- **Phase 6**: `T020` can run in parallel with final test prep before `T021`.

### Parallel Example: User Story 2

```text
Parallel:
- T011: PostgreSQL integration tests in PostgresEventStoreIntegrationTest.java
- T012: Controller unit tests for metadata=key=value in EventControllerTest.java
- T014: InMemoryEventStore metadataFilter parity in InMemoryEventStore.java
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1: Setup (`T001`–`T003`)
2. Complete Phase 2: Foundational (`T004`–`T008`)
3. Complete Phase 3: User Story 1 (`T009`–`T010`)
4. **STOP and VALIDATE**: Run `mvn test` and verify restart durability against Testcontainers PostgreSQL.

### Incremental Delivery

1. Setup + Foundational → `EventStore` interface and Flyway DDL ready
2. User Story 1 → Durable PostgreSQL persistence + restart survival (MVP)
3. User Story 2 → Indexed queries, `metadata=key=value` `GIN` filter, and SQL dashboard aggregations
4. User Story 3 → `503 STORAGE_UNAVAILABLE` error contract and `/actuator/health` DB readiness
5. Polish → `README.md` sync and full `mvn test` verification
