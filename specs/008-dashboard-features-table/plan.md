# Implementation Plan: Spec Kit Feature Execution Summary Table

**Branch**: `008-dashboard-features-table` | **Date**: 2026-12-13 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/008-dashboard-features-table/spec.md)

**Input**: Feature specification from `/specs/008-dashboard-features-table/spec.md`

## Summary

Enhance the Spec Kit Telemetry Observability dashboard and its backing `GET /api/v1/events?view=dashboard` endpoint to add a paginated **Feature Execution Summary** table. Telemetry events within the selected `recordedAt` time window are grouped server-side by `metadata.feature` (with null/missing/blank values grouped as `"Unspecified"`), sorted by latest `recordedAt` descending, paginated at 5 rows per page via an independent `featurePage` query parameter, and rendered in the dashboard UI with sequential row numbering, distinct users/agents, derived `Completed` / `In Progress` status, summed `durationMs`, command count, and last execution timestamp.

## Technical Context

**Language/Version**: Java 17 (LTS)  
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`), PostgreSQL, Flyway, Micrometer Tracing (OpenTelemetry bridge), Prometheus registry, Lombok; Vanilla HTML/CSS/JS frontend (`src/main/resources/static/`)  
**Storage**: PostgreSQL (`telemetry_events` table with JSONB `metadata`) via `PostgresEventStore`, plus `InMemoryEventStore` for non-PostgreSQL profiles/unit tests  
**Testing**: JUnit 5, Spring Boot Test, MockMvc, Testcontainers (PostgreSQL)  
**Target Platform**: JVM server serving REST API and static SPA from same origin (`/`)  
**Project Type**: Single web-service (Spring Boot backend + embedded static SPA frontend)  
**Performance Goals**: Single-round-trip dashboard aggregation (`GET /api/v1/events?view=dashboard`) with server-side SQL/in-memory grouping and pagination  
**Constraints**:
- Constitution v2.0.0 compliance (Java 17, Spring Boot 3.x, Maven, Lombok, JUnit 5; uniform JSON REST & error contracts; structured logs with `traceId`/`spanId`; custom latency timers & tagged counters; no OTLP span export; resilient telemetry isolation; synchronized `README.md` update)
- Backward compatibility for `GET /api/v1/events?view=dashboard` callers omitting `featurePage`
**Scale/Scope**: Paginated at 5 feature groups per page (`FEATURE_PAGE_SIZE = 5`), supporting arbitrary numbers of feature groups across `1h`, `1d`, `10d`, `30d`, and `all` periods

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

1. **Standardized Technology Stack (Principle I)**: PASS — Uses Java 17, Spring Boot 3.4.5, Apache Maven, Lombok (`@Value`, `@Builder`), and JUnit 5. No new external dependencies required.
2. **Uniform JSON REST & Error Contracts (Principle II)**: PASS — Extends existing `GET /api/v1/events?view=dashboard` JSON response (`DashboardResponse`) and validates `featurePage >= 0` using `IllegalArgumentException` mapped to standardized `ErrorResponse` (`errorCode`, `errorMessage`).
3. **Observability & Telemetry (Principle III)**: PASS — Existing `EventController` structured logging (`traceId`/`spanId` via MDC), custom latency timers, and tagged success/error counters apply to all `view=dashboard` requests including `featurePage`; no OTLP exporter added.
4. **Resilient Telemetry Isolation (Principle IV)**: PASS — No changes to telemetry isolation guarantees.
5. **Development Workflow & Quality Gates**: PASS — Plan includes JUnit 5 unit and integration tests for both `InMemoryEventStore` and `PostgresEventStore`, controller validation tests, and synchronized `README.md` update.

*Post-Design Re-Check (after Phase 1)*: All gates remain PASS. The `featurePage` parameter and `features` response field integrate cleanly into the existing `EventController` / `EventIngestionService` / `EventStore` architecture with zero constitution violations.

## Project Structure

### Documentation (this feature)

```text
specs/008-dashboard-features-table/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   └── dashboard-features-api.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/
├── main/
│   ├── java/com/example/telemetry/
│   │   ├── controller/
│   │   │   └── EventController.java                 # Add optional featurePage param
│   │   ├── model/
│   │   │   ├── DashboardResponse.java               # Add features field
│   │   │   ├── FeatureExecutionSummary.java         # New projection model
│   │   │   └── FeatureSummaryPageResponse.java      # New paginated wrapper
│   │   ├── service/
│   │   │   └── EventIngestionService.java           # Validate featurePage & pass to EventStore
│   │   └── store/
│   │       ├── EventStore.java                      # Add FEATURE_PAGE_SIZE & overload
│   │       ├── InMemoryEventStore.java              # In-memory feature grouping & pagination
│   │       └── PostgresEventStore.java              # SQL feature grouping & pagination
│   └── resources/static/
│       ├── index.html                               # Feature Execution Summary section & pagination
│       ├── app.js                                   # State, rendering, pagination handlers
│       └── styles.css                               # Status badge & tag list styling
└── test/
    └── java/com/example/telemetry/
        ├── controller/
        │   ├── EventControllerTest.java             # MockMvc tests for featurePage & validation
        │   └── EventControllerIntegrationTest.java  # End-to-end dashboard feature summary tests
        └── store/
            ├── InMemoryEventStoreTest.java          # Unit tests for grouping, status, sort, paging
            └── PostgresEventStoreIntegrationTest.java # PostgreSQL SQL aggregation tests
README.md                                            # Synchronized documentation update
```

**Structure Decision**: Single Spring Boot project with embedded static SPA under `src/main/resources/static/`, extending the existing `DashboardResponse` / `EventStore` / `app.js` vertical slice.

## Complexity Tracking

> No Constitution Check violations; no complexity exemptions needed.
