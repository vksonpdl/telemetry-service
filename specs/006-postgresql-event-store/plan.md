# Implementation Plan: PostgreSQL Event Store

**Branch**: `006-postgresql-event-store` | **Date**: 2026-12-12 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/006-postgresql-event-store/spec.md`

## Summary

Replace `InMemoryEventStore` as the default event persistence layer with a PostgreSQL-backed implementation (`PostgresEventStore`) behind a common `EventStore` interface, retaining `InMemoryEventStore` as an opt-in non-default implementation. Events are stored in a `telemetry_events` table with `JSONB` `metadata`, B-tree indexes on scalar query/sort columns, and a `GIN` index on `metadata`, managed idempotently via Flyway migrations. The REST layer adds optional `metadata=key=value` filtering on `GET /api/v1/events` and maps database failures (`DataAccessException`) to HTTP `503` (`STORAGE_UNAVAILABLE`) while keeping Actuator health, Micrometer Tracing, Prometheus metrics, and structured logs operational.

## Technical Context

**Language/Version**: Java 17 (LTS)  
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`), `org.postgresql:postgresql`, `org.flywaydb:flyway-core`, `org.flywaydb:flyway-database-postgresql`, Micrometer Tracing (`micrometer-tracing-bridge-otel`), `micrometer-registry-prometheus`, Lombok  
**Storage**: PostgreSQL 14+ (`telemetry_events` table with `JSONB` + B-tree & `GIN` indexes); `InMemoryEventStore` retained as opt-in (`telemetry.store.type=in-memory`)  
**Testing**: JUnit 5 (`spring-boot-starter-test`), Testcontainers (`org.testcontainers:junit-jupiter`, `org.testcontainers:postgresql` with `disabledWithoutDocker = true`)  
**Target Platform**: JVM / Linux & Windows developer workstations  
**Project Type**: Standalone Spring Boot REST web service  
**Performance Goals**: `< 50 ms` p95 single-event lookup (`eventId`) and `< 200 ms` p95 time-windowed queries/dashboard aggregations at 100,000+ events; `100+` events/sec concurrent ingestion  
**Constraints**: Uniform `errorCode`/`errorMessage` JSON error contracts; OTLP export remains unavailable; unit tests must run without Docker  
**Scale/Scope**: Single-service telemetry ingestion, retrieval, summary, and dashboard APIs (~100k+ events target benchmark)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status | Verification |
|-----------|--------|--------------|
| **I. Standardized Technology Stack** | PASS | Java 17, Spring Boot 3.4.5, Maven, Lombok, JUnit 5. |
| **II. Uniform JSON REST & Error Contracts** | PASS | All endpoints remain `application/json`; malformed `metadata` returns `400 VALIDATION_ERROR` and DB failures return `503 STORAGE_UNAVAILABLE` with `{errorCode, errorMessage}`. |
| **III. Observability & Telemetry (NON-NEGOTIABLE)** | PASS | Actuator (`/actuator/health` with DB indicator), Micrometer Tracing (OTel bridge), Prometheus metrics, structured `traceId`/`spanId` logs, and custom endpoint timers/counters preserved; OTLP export remains absent. |
| **IV. Resilient Telemetry Isolation** | PASS | DB exceptions are caught cleanly in `GlobalExceptionHandler` with error metrics/logs recorded; observability failures cannot break API responses. |
| **Governance & `README.md` Sync** | PASS | Plan includes synchronized `README.md` update for PostgreSQL architecture, env configuration, and Testcontainers/local setup. |

*Post-Phase 1 Re-check*: All design artifacts (`data-model.md`, `contracts/events-api.md`, `quickstart.md`) adhere to the Constitution with zero violations.

## Project Structure

### Documentation (this feature)

```text
specs/006-postgresql-event-store/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output
├── data-model.md        # Phase 1 output
├── quickstart.md        # Phase 1 output
├── contracts/           # Phase 1 output
│   └── events-api.md
└── tasks.md             # Phase 2 output (/speckit-tasks command)
```

### Source Code (repository root)

```text
pom.xml
README.md
src/
├── main/
│   ├── java/com/example/telemetry/
│   │   ├── controller/
│   │   │   └── EventController.java          # Add optional metadata=key=value param
│   │   ├── exception/
│   │   │   └── GlobalExceptionHandler.java   # Add DataAccessException -> 503 STORAGE_UNAVAILABLE
│   │   ├── service/
│   │   │   └── EventIngestionService.java    # Depend on EventStore interface + metadata filter
│   │   └── store/
│   │       ├── EventStore.java               # New common store abstraction
│   │       ├── PostgresEventStore.java       # New default PostgreSQL + JSONB store
│   │       └── InMemoryEventStore.java       # Implements EventStore (opt-in non-default)
│   └── resources/
│       ├── application.yml                   # Datasource, Hikari, Flyway, telemetry.store.type
│       └── db/migration/
│           └── V1__create_telemetry_events_table.sql
└── test/
    ├── java/com/example/telemetry/
    │   ├── controller/                       # Controller unit tests (no Docker)
    │   ├── service/                          # Service unit tests (no Docker)
    │   └── store/
    │       ├── InMemoryEventStoreTest.java   # Existing unit tests (no Docker)
    │       └── PostgresEventStoreIntegrationTest.java  # Testcontainers PostgreSQL IT
    └── resources/
        └── application-test.yml              # Unit test defaults (in-memory profile)
```

**Structure Decision**: Single-project Maven layout matching existing `src/main/java/com/example/telemetry/*` packages, adding Flyway migrations under `src/main/resources/db/migration/` and Testcontainers integration tests under `src/test/java/com/example/telemetry/`.

## Complexity Tracking

No Constitution violations; no extra complexity justification required.
