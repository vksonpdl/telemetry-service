# Implementation Plan: Async Event Ingestion

**Branch**: `012-async-event-ingestion` | **Date**: 2026-12-14 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/012-async-event-ingestion/spec.md)

**Input**: Feature specification from `/specs/012-async-event-ingestion/spec.md`

## Summary

Update `POST /api/v1/events` so that request parsing and Bean Validation (`@Valid`) execute synchronously on the HTTP request thread—returning `400 Bad Request` immediately for invalid payloads—while valid requests immediately return `202 Accepted` (`eventId`, `traceId`, `status`, `recordedAt`) and offload `EventStore.record(event)` persistence, custom span lifecycle, and ingestion metrics to a dedicated background `ThreadPoolTaskExecutor` with Micrometer/OpenTelemetry trace and MDC context propagation.

## Technical Context

**Language/Version**: Java 17 (LTS)  
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`), Micrometer Tracing (OpenTelemetry bridge), Micrometer Prometheus registry, Lombok  
**Storage**: Configured `EventStore` (`PostgresEventStore` via Spring JDBC + Flyway, or `InMemoryEventStore` when `TELEMETRY_STORE_TYPE=memory`)  
**Testing**: JUnit 5, Spring Boot Test (`MockMvc`), Mockito, AssertJ  
**Target Platform**: JVM server (Windows / Linux / Docker)  
**Project Type**: Single-module Spring Boot REST web service  
**Performance Goals**: `POST /api/v1/events` returns `202 Accepted` in < 50 ms p95 under normal load, decoupled from `EventStore` write latency  
**Constraints**: Preserve existing JSON contracts and synchronous `400 Bad Request` validation; reject excess requests synchronously with `503 Service Unavailable` (`QUEUE_FULL`) when the bounded queue is saturated; propagate `traceId`/`spanId` and MDC to background threads; isolate background storage failures; support graceful executor shutdown  
**Scale/Scope**: Focused refactor of `POST /api/v1/events` ingestion path, async executor configuration, metrics/error isolation, JUnit 5 tests, and synchronized `README.md` / `docs/` updates

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Standardized Technology Stack**: Java 17, Spring Boot 3.4.5, Apache Maven, Lombok, JUnit 5. **PASS**.
- **II. Uniform JSON REST & Error Contracts**: `application/json` preserved; `202 Accepted` (`EventIngestionResponse`) and `400 Bad Request` (`ErrorResponse` with `errorCode` and `errorMessage`) unchanged. **PASS**.
- **III. Observability & Telemetry (NON-NEGOTIABLE)**: Spring Boot Actuator, Micrometer Tracing (OpenTelemetry bridge, OTLP export disabled), Prometheus registry; structured logs with `traceId` and `spanId` propagated to background worker threads via `TaskDecorator`; custom latency timers (`telemetry_api_request_duration`, `telemetry_event_processing_duration`) and tagged counters (`telemetry_api_requests_total`, `telemetry_events_ingested_total`, `telemetry_events_errors_total`). **PASS**.
- **IV. Resilient Telemetry Isolation**: Telemetry/metric recording failures remain isolated in `TelemetryMetricsRecorder`, and background `EventStore` failures are caught, logged, and metered without failing the HTTP endpoint. **PASS**.
- **Development Workflow & Quality Gates**: JUnit 5 tests will verify async non-blocking acceptance, synchronous validation rejection, background persistence, trace/span log correlation, and metrics; synchronized updates to `README.md` and `docs/*.md` are included in scope. **PASS**.

*Post-Design Re-Check*: Phase 1 design (`data-model.md`, `contracts/post-events-async.md`, `quickstart.md`) introduces no new dependencies, no breaking contract changes, and full compliance with all five constitution gates. **PASS**.

## Project Structure

### Documentation (this feature)

```text
specs/012-async-event-ingestion/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   └── post-events-async.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/
├── main/
│   ├── java/com/example/telemetry/
│   │   ├── config/              # New AsyncConfig (ThreadPoolTaskExecutor + ContextPropagatingTaskDecorator)
│   │   ├── controller/          # EventController (sync @Valid + immediate 202 Accepted)
│   │   ├── exception/           # GlobalExceptionHandler (sync 400 Bad Request)
│   │   ├── model/               # EventIngestionRequest, EventIngestionResponse, TelemetryEvent, ErrorResponse
│   │   ├── service/             # EventIngestionService (async submission + background persistence/observability), TelemetryMetricsRecorder
│   │   └── store/               # EventStore, PostgresEventStore, InMemoryEventStore
│   └── resources/
│       └── application.yml      # telemetry.ingestion.async.* executor tuning properties
└── test/
    └── java/com/example/telemetry/
        ├── controller/          # EventController tests (sync validation, immediate 202)
        └── service/             # EventIngestionService async tests (non-blocking, trace propagation, failure isolation)
docs/                            # Synchronized documentation updates per Constitution
README.md                        # Synchronized high-level summary if affected
```

**Structure Decision**: Single-module Maven/Spring Boot layout matching the existing repository structure. Adding a dedicated `config/AsyncConfig.java` (or configuring the executor bean in `config/`) keeps executor tuning, context propagation, and graceful shutdown cleanly separated from business logic in `EventIngestionService`.

## Complexity Tracking

> No Constitution Check violations; table intentionally empty.
