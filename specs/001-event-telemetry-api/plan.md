# Implementation Plan: Event Telemetry Service API

**Branch**: `001-event-telemetry-api` | **Date**: 2026-12-08 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/001-event-telemetry-api/spec.md)

**Input**: Feature specification from `/specs/001-event-telemetry-api/spec.md`

## Summary

Build a standalone Spring Boot 3.4.x REST API on Java 17 (`telemetry-service`) that ingests application events via `POST /api/v1/events`, processes each event inside a custom OpenTelemetry span (via `micrometer-tracing-bridge-otel`), stores thread-safe aggregated counts in memory for `GET /api/v1/events/summary`, exposes `/actuator/health`, `/actuator/metrics`, and `/actuator/prometheus` (via `micrometer-registry-prometheus`), emits structured JSON logs with `traceId` and `spanId`, and supports configurable OTLP export (`opentelemetry-exporter-otlp`) via `application.yml` and environment variables alongside an optional `docker-compose.yml` for a local Jaeger OTLP collector.

## Technical Context

**Language/Version**: Java 17 (LTS)
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`), `io.micrometer:micrometer-tracing-bridge-otel`, `io.opentelemetry:opentelemetry-exporter-otlp`, `io.micrometer:micrometer-registry-prometheus`, `org.projectlombok:lombok`
**Storage**: In-memory thread-safe store (`ConcurrentHashMap` + `LongAdder`)
**Testing**: JUnit 5 (`spring-boot-starter-test` with MockMvc, AssertJ, and Micrometer/Tracing verification)
**Target Platform**: JVM (Java 17) standalone web service / containerized Linux or Windows local execution
**Project Type**: Standalone REST web-service (Apache Maven)
**Performance Goals**: Lock-free concurrent event aggregation; sub-50ms local API response times
**Constraints**: Telemetry/OTLP export failures MUST never break or block API functionality; OTLP export configurable via `application.yml` so local runs succeed without a collector
**Scale/Scope**: Single-service standalone API with 2 REST endpoints, 3 Actuator endpoints, 3 custom domain metrics + per-endpoint timers/counters, and optional local Jaeger via `docker-compose.yml`

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / Constraint | Pre-Design Check | Post-Design Check |
|---|---|---|
| **I. Standardized Technology Stack** (Java 17, latest Spring Boot 3.x, Maven, Lombok, JUnit 5) | PASS — `pom.xml` targets Java 17, Spring Boot `3.4.5`, Lombok, and JUnit 5 | PASS — Confirmed in `research.md` and Maven structure |
| **II. Uniform JSON REST & Error Contracts** (JSON responses, `errorCode` + `errorMessage` on errors) | PASS — All endpoints produce JSON; `GlobalExceptionHandler` returns `ErrorResponse(errorCode, errorMessage)` | PASS — Verified in `contracts/openapi.yaml` and `data-model.md` |
| **III. Observability & Telemetry (NON-NEGOTIABLE)** (Actuator, Micrometer Tracing OTel bridge, OTLP exporter, Prometheus registry, structured logs with `traceId`/`spanId`, per-endpoint timers & tagged success/error counters) | PASS — All 4 dependencies included; custom span + structured JSON logs + `telemetry_events_ingested_total`, `telemetry_events_errors_total`, `telemetry_event_processing_duration`, plus per-endpoint timers/counters | PASS — Verified in `research.md` and `contracts/openapi.yaml` |
| **IV. Resilient Telemetry Isolation** (Telemetry export failures must never break API functionality) | PASS — OTLP export defaults to disabled locally and exports asynchronously/defensively when enabled | PASS — Confirmed in `research.md` and `quickstart.md` |

## Project Structure

### Documentation (this feature)

```text
specs/001-event-telemetry-api/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   └── openapi.yaml
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
pom.xml
docker-compose.yml
src/
├── main/
│   ├── java/com/example/telemetry/
│   │   ├── TelemetryServiceApplication.java
│   │   ├── config/
│   │   │   └── ObservabilityConfig.java
│   │   ├── controller/
│   │   │   └── EventController.java
│   │   ├── exception/
│   │   │   └── GlobalExceptionHandler.java
│   │   ├── model/
│   │   │   ├── ErrorResponse.java
│   │   │   ├── EventIngestionRequest.java
│   │   │   ├── EventIngestionResponse.java
│   │   │   ├── EventSummaryResponse.java
│   │   │   ├── Severity.java
│   │   │   └── TelemetryEvent.java
│   │   ├── service/
│   │   │   ├── EventIngestionService.java
│   │   │   └── TelemetryMetricsRecorder.java
│   │   └── store/
│   │       └── InMemoryEventStore.java
│   └── resources/
│       └── application.yml
└── test/
    └── java/com/example/telemetry/
        ├── controller/
        │   └── EventControllerIntegrationTest.java
        ├── service/
        │   └── EventIngestionServiceTest.java
        └── store/
            └── InMemoryEventStoreTest.java
```

**Structure Decision**: Standard single-module Apache Maven Spring Boot project at repository root (`src/main/java/com/example/telemetry/...` and `src/test/java/com/example/telemetry/...`) with root `pom.xml` and `docker-compose.yml` for the optional local Jaeger OTLP collector.

## Complexity Tracking

No Constitution violations or exceptions required.
