# Implementation Plan: Remove Top 5 Slowest Operations from Dashboard

**Branch**: `009-remove-slowest-operations` | **Date**: 2026-12-13 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/009-remove-slowest-operations/spec.md)

**Input**: Feature specification from `/specs/009-remove-slowest-operations/spec.md`

## Summary

Remove the **Top 5 Slowest Operations** widget from the Spec Kit Telemetry Observability dashboard UI (`index.html`, `app.js`, `styles.css`), remove the `slowestEvents` projection from `DashboardResponse` and both event store implementations (`InMemoryEventStore`, `PostgresEventStore`), update the corresponding unit/integration tests, and synchronize `README.md` with the updated dashboard layout and summary contract. Raw event ingestion, storage (`duration_ms`), and raw event retrieval remain unchanged.

## Technical Context

**Language/Version**: Java 17 (LTS) + Vanilla HTML5 / CSS3 / ES6+ JavaScript (same-origin static SPA)

**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`), Lombok, Flyway, Micrometer Tracing (OpenTelemetry bridge), Prometheus registry

**Storage**: PostgreSQL (`PostgresEventStore` via Spring JDBC + Flyway) and `InMemoryEventStore` (no schema migration required; `telemetry_events.duration_ms` is preserved)

**Testing**: JUnit 5, Spring Boot Test (`MockMvc`), AssertJ, Testcontainers (PostgreSQL)

**Target Platform**: JVM (Java 17) web service + modern desktop/mobile browsers

**Project Type**: Single Spring Boot web service with embedded static SPA (`src/main/resources/static/`)

**Performance Goals**: Reduced dashboard summary computation cost by eliminating the top-5 slowest-operations sort/query; existing dashboard response and polling targets preserved

**Constraints**: Preserve `durationMs` on raw `TelemetryEvent` ingestion/retrieval; update `README.md` in sync with dashboard/API changes; maintain Constitution observability and error contract standards

**Scale/Scope**: Single dashboard widget removal across UI (3 static files), backend model/stores (4 Java files), tests (4 test files), and `README.md`

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Standardized Technology Stack**: PASS — Uses existing Java 17, Spring Boot 3.4.5, Maven, Lombok, JUnit 5; no new dependencies introduced.
- **II. Uniform JSON REST & Error Contracts**: PASS — `GET /api/v1/events?view=dashboard` continues returning standard `application/json` and standardized `errorCode`/`errorMessage` error payloads.
- **III. Observability & Telemetry (NON-NEGOTIABLE)**: PASS — Structured logging (`traceId`, `spanId`), latency timers, and tagged success/error counters on `EventController` and stores remain unchanged; OTLP export remains unavailable.
- **IV. Resilient Telemetry Isolation**: PASS — No changes to telemetry isolation behavior.
- **Development Workflow & Quality Gates**: PASS — Plan includes updating JUnit 5 tests for all modified components and updating root `README.md` to match the updated dashboard widgets and `DashboardResponse` JSON contract.

*Post-Design Re-Check*: All Phase 1 artifacts (`data-model.md`, `contracts/dashboard-api.md`, `quickstart.md`) comply with all Constitution principles and gates. Zero violations.

## Project Structure

### Documentation (this feature)

```text
specs/009-remove-slowest-operations/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── dashboard-api.md # Phase 1 output (/speckit-plan command)
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
README.md
src/
├── main/
│   ├── java/com/example/telemetry/
│   │   ├── model/
│   │   │   └── DashboardResponse.java
│   │   └── store/
│   │       ├── EventStore.java
│   │       ├── InMemoryEventStore.java
│   │       └── PostgresEventStore.java
│   └── resources/static/
│       ├── index.html
│       ├── app.js
│       └── styles.css
└── test/
    └── java/com/example/telemetry/
        ├── controller/
        │   ├── EventControllerTest.java
        │   └── EventControllerIntegrationTest.java
        └── store/
            ├── InMemoryEventStoreTest.java
            └── PostgresEventStoreIntegrationTest.java
```

**Structure Decision**: Single Spring Boot Maven project (`src/main` + `src/test` + embedded static SPA under `src/main/resources/static/`). Only the files listed above require modification.

## Complexity Tracking

No Constitution violations or complexity exceptions required.
