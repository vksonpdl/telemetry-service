# Implementation Plan: All-Time Period Option for Telemetry Observability

**Branch**: `007-all-time-period-option` | **Date**: 2026-12-13 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/007-all-time-period-option/spec.md)

**Input**: Feature specification from `/specs/007-all-time-period-option/spec.md`

## Summary

Extend the Spec Kit Telemetry Observability dashboard and its backing event retrieval API (`GET /api/v1/events`) with an **All Time** (`period=all`) option that queries the complete stored telemetry dataset without a rolling lookback cutoff. Both `PostgresEventStore` and `InMemoryEventStore` already treat `since == null` as an unbounded query across `telemetry_events`; the change introduces `all` as an explicit recognized `period` token in `EventIngestionService`, enforces mutual exclusivity with `since` (returning a standardized JSON validation error with `errorCode` and `errorMessage`), adds the `All Time` option to the dashboard selector (`index.html`), updates empty-state and badge copy in `app.js`, and synchronizes `README.md` and JUnit 5 tests.

## Technical Context

**Language/Version**: Java 17 (LTS)  
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`), Lombok, Micrometer Tracing (OpenTelemetry bridge), Prometheus registry, Flyway, Vanilla HTML/CSS/JS static dashboard  
**Storage**: PostgreSQL (`PostgresEventStore` via `NamedParameterJdbcTemplate`) and `InMemoryEventStore` (for unit/slice tests)  
**Testing**: JUnit 5, Spring Boot Test (`MockMvc`), AssertJ, Testcontainers (PostgreSQL integration tests)  
**Target Platform**: JVM / Linux or Windows server (Spring Boot embedded Tomcat) + modern web browsers  
**Project Type**: Single-project Spring Boot REST microservice with same-origin static SPA dashboard (`src/main/resources/static/`)  
**Performance Goals**: Complete `All Time` dashboard queries (`view=dashboard&period=all`) in `< 500ms` for datasets up to 50,000 events  
**Constraints**: Preserve `1d` (`1 Day`) as the initial dashboard default; maintain backward compatibility for `1h`, `1d`, `10d`, `30d`, `since`, and parameterless `GET /api/v1/events`; reject conflicting `period=all` + `since` with `400 Bad Request` (`errorCode`, `errorMessage`); keep OTLP span export disabled per Constitution  
**Scale/Scope**: Datasets up to 50,000+ stored events; server-side top-5 capping (`topUsers`, `slowestEvents`) and 5-item pagination (`errors`) keep response payloads bounded

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Standardized Technology Stack**: PASS — Uses Java 17, Spring Boot 3.4.5, Apache Maven, Lombok, and JUnit 5 with no new dependencies.
- **II. Uniform JSON REST & Error Contracts**: PASS — `GET /api/v1/events` continues producing `application/json`; invalid `period` values and conflicting `period=all` + `since` combinations throw `IllegalArgumentException` mapped by `GlobalExceptionHandler` to standardized JSON (`errorCode`, `errorMessage`).
- **III. Observability & Telemetry (NON-NEGOTIABLE)**: PASS — Existing `EventController` structured logging (`traceId`/`spanId`), latency timers, and tagged success/error counters cover `period=all` requests; OTLP export remains disabled.
- **IV. Resilient Telemetry Isolation**: PASS — Telemetry recording/export remains isolated from API request handling.
- **Development Workflow & Quality Gates**: PASS — Plan includes JUnit 5 unit and integration tests for functional behavior, JSON error contracts, observability signals, and synchronized updates to `README.md`.

*Post-Design Re-Check*: Confirmed after Phase 1 artifacts (`research.md`, `data-model.md`, `contracts/events-api.yaml`, `quickstart.md`) — zero violations, no complexity tracking entries required.

## Project Structure

### Documentation (this feature)

```text
specs/007-all-time-period-option/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   └── events-api.yaml  # OpenAPI contract for GET /api/v1/events with period=all
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/
├── main/
│   ├── java/com/example/telemetry/
│   │   ├── controller/EventController.java
│   │   ├── model/DashboardResponse.java
│   │   ├── service/EventIngestionService.java
│   │   └── store/
│   │       ├── EventStore.java
│   │       ├── InMemoryEventStore.java
│   │       └── PostgresEventStore.java
│   └── resources/
│       └── static/
│           ├── index.html
│           └── app.js
└── test/
    └── java/com/example/telemetry/
        ├── controller/
        │   ├── EventControllerTest.java
        │   └── EventControllerIntegrationTest.java
        ├── service/EventIngestionServiceTest.java
        └── store/
            ├── InMemoryEventStoreTest.java
            └── PostgresEventStoreIntegrationTest.java
README.md
```

**Structure Decision**: Single Spring Boot Maven project with static dashboard assets served from `src/main/resources/static/`. Changes are localized to `EventIngestionService`, `index.html`, `app.js`, `README.md`, and the corresponding JUnit 5 test suites.

## Complexity Tracking

No constitution violations or structural exceptions required.
