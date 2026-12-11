# Implementation Plan: Telemetry Observability Single Page Dashboard

**Branch**: `004-telemetry-observability-dashboard` | **Date**: 2026-12-11 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/004-telemetry-observability-dashboard/spec.md)

**Input**: Feature specification from `/specs/004-telemetry-observability-dashboard/spec.md`

## Summary

Deliver a same-origin Single Page Application (SPA) observability dashboard served from `src/main/resources/static/index.html` at `/`, backed by server-side time-window filtering (`period` / `since`) and an aggregated dashboard projection (`?view=dashboard&period=...&page=...`) on `GET /api/v1/events`. The backend computes Top 5 Active Users, Top 5 Slowest Operations, and 5-row-per-page Error Event Logs in a single round-trip while preserving full backward compatibility for existing `GET /api/v1/events` callers.

## Technical Context

**Language/Version**: Java 17 (LTS) backend; HTML5 / CSS3 / Vanilla ES6+ JavaScript static SPA  
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`), Micrometer Tracing (`micrometer-tracing-bridge-otel`), OpenTelemetry OTLP Exporter, Micrometer Prometheus Registry, Lombok  
**Storage**: Thread-safe in-memory `InMemoryEventStore` (`ConcurrentLinkedDeque` + `ConcurrentHashMap`) with single-pass time-windowed aggregation  
**Testing**: JUnit 5, Spring Boot Test (`MockMvc`), `InMemoryEventStoreTest`, `EventIngestionServiceTest`, `EventControllerIntegrationTest`  
**Target Platform**: JVM (Linux / Windows) serving HTTP on port 8080 (`http://localhost:8080/`)  
**Project Type**: Single Maven web-service project with embedded static SPA assets  
**Performance Goals**: `< 300ms` end-to-end dashboard refresh (target `< 50ms` server-side aggregation) for datasets up to 50,000 events  
**Constraints**: Constitution v1.1.0 compliance (standardized `errorCode`/`errorMessage` JSON errors, `traceId`/`spanId` structured logs, custom latency timers & outcome counters, resilient telemetry isolation, root `README.md` synchronization)  
**Scale/Scope**: Up to 50,000 in-memory events; 1 SPA view (`index.html`, `styles.css`, `app.js`); 1 enhanced REST endpoint (`GET /api/v1/events`)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Standardized Technology Stack**: PASS — Uses Java 17, Spring Boot 3.4.5, Maven, Lombok, and JUnit 5. Static SPA assets require no additional build toolchain.
- **II. Uniform JSON REST & Error Contracts**: PASS — `GET /api/v1/events` (both list and `view=dashboard` modes) produces `application/json`; invalid query parameters return standardized `ErrorResponse` (`errorCode`, `errorMessage`) via `GlobalExceptionHandler`.
- **III. Observability & Telemetry (NON-NEGOTIABLE)**: PASS — `GET /api/v1/events` continues recording custom latency timers and tagged `success`/`error` counters (with `errorCode` tag on failures) and emitting structured logs with `traceId` and `spanId`.
- **IV. Resilient Telemetry Isolation**: PASS — Metrics and tracing calls remain isolated in `TelemetryMetricsRecorder` and span helpers so telemetry failures never degrade API or dashboard responses.
- **Development Workflow & Quality Gates (README Synchronization)**: PASS — Plan includes synchronized updates to root `README.md` for the `/` dashboard route and `GET /api/v1/events` query parameters.

## Project Structure

### Documentation (this feature)

```text
specs/004-telemetry-observability-dashboard/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   └── events-dashboard-api.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/main/
├── java/com/example/telemetry/
│   ├── controller/
│   │   └── EventController.java          # Enhanced GET /api/v1/events (period, since, view, page)
│   ├── exception/
│   │   └── GlobalExceptionHandler.java   # Standardized errorCode/errorMessage for query validation
│   ├── model/
│   │   ├── DashboardResponse.java        # Aggregated dashboard payload (topUsers, slowestEvents, errors)
│   │   ├── ErrorPageResponse.java        # Paginated error slice (content, page, size, totalElements, totalPages)
│   │   └── TopUserCount.java             # { user, count } projection
│   ├── service/
│   │   └── EventIngestionService.java    # Time-window parsing & dashboard aggregation orchestration
│   └── store/
│       └── InMemoryEventStore.java       # Time-window filtering & single-pass dashboard aggregation
└── resources/
    └── static/
        ├── index.html                    # Single Page Application shell
        ├── styles.css                    # High-contrast observability grid & responsive styles
        └── app.js                        # State management, fetch client, chart/table rendering

src/test/java/com/example/telemetry/
├── controller/
│   └── EventControllerIntegrationTest.java  # Dashboard view, time-window, pagination, error contract, static / tests
├── service/
│   └── EventIngestionServiceTest.java       # Period/since validation and aggregation unit tests
└── store/
    └── InMemoryEventStoreTest.java          # 50k-event performance & edge-case aggregation tests

README.md                                    # Synchronized documentation for UI & API query params
```

**Structure Decision**: Single Maven project (`telemetry-service`) following the existing `controller` / `service` / `store` / `model` / `exception` package layout, with static SPA assets placed under Spring Boot's default `src/main/resources/static/` directory for zero-CORS same-origin hosting at `/`.

## Complexity Tracking

No constitution violations or unjustified complexity introduced.
