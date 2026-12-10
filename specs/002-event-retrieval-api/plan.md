# Implementation Plan: Event Store Persistence & Retrieval

**Branch**: `002-event-retrieval-api` | **Date**: 2026-12-10 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/002-event-retrieval-api/spec.md)

**Input**: Feature specification from `/specs/002-event-retrieval-api/spec.md`

## Summary

Enhance `InMemoryEventStore` to persist full `TelemetryEvent` instances in chronological order with O(1) lookup by `eventId` alongside existing summary counters. Extend `EventIngestionService` with thread-safe retrieval methods (`getEvents(String eventType)` and `getEventById(String eventId)`) and expose `GET /api/v1/events` (with optional non-blank `eventType` filter) and `GET /api/v1/events/{eventId}` in `EventController`, preserving full OpenTelemetry/Micrometer observability and standardized JSON error handling (`errorCode`, `errorMessage`) via `GlobalExceptionHandler`.

## Technical Context

**Language/Version**: Java 17 (LTS)  
**Primary Dependencies**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`), Micrometer Tracing (`micrometer-tracing-bridge-otel`), OpenTelemetry OTLP exporter, Micrometer Prometheus registry, Lombok  
**Storage**: Thread-safe in-memory collections (`ConcurrentLinkedDeque` + `ConcurrentHashMap`) for process-lifetime unbounded retention  
**Testing**: JUnit 5, Spring Boot Test (`@SpringBootTest`, `@WebMvcTest`, `MockMvc`)  
**Target Platform**: JVM (Java 17+) standalone web service  
**Project Type**: Web service (REST API)  
**Performance Goals**: Sub-millisecond in-memory event lookup by `eventId` and linear-time snapshot/filtering over retained events  
**Constraints**: Thread-safe under concurrent ingestion and retrieval; telemetry export failures must never degrade REST API responses  
**Scale/Scope**: Single-process in-memory telemetry service; 2 new GET endpoints (`GET /api/v1/events`, `GET /api/v1/events/{eventId}`) and store/service enhancements

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Gate Requirement | Status |
|-----------|-----------------|--------|
| **I. Standardized Technology Stack** | Java 17, Spring Boot 3.x, Maven, Lombok, JUnit 5 | PASS |
| **II. Uniform JSON REST & Error Contracts** | `application/json` responses; standardized `ErrorResponse` (`errorCode`, `errorMessage`) for 400 and 404 | PASS |
| **III. Observability & Telemetry (NON-NEGOTIABLE)** | Structured logs with `traceId`/`spanId`; custom latency timers and tagged success/error counters on all new endpoints | PASS |
| **IV. Resilient Telemetry Isolation** | Telemetry/metrics/export failures isolated and never propagate to API callers | PASS |

No constitution violations. Post-design check: all Phase 1 contracts and data-model additions remain fully compliant.

## Project Structure

### Documentation (this feature)

```text
specs/002-event-retrieval-api/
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
src/main/java/com/example/telemetry/
├── controller/
│   └── EventController.java           # Add GET /api/v1/events and GET /api/v1/events/{eventId}
├── exception/
│   ├── EventNotFoundException.java    # New exception for missing eventId (404 EVENT_NOT_FOUND)
│   └── GlobalExceptionHandler.java    # Handle EventNotFoundException and blank-filter validation
├── model/
│   └── TelemetryEvent.java            # Existing immutable event model returned by retrieval endpoints
├── service/
│   ├── EventIngestionService.java     # Add getEvents(String eventType) and getEventById(String eventId)
│   └── TelemetryMetricsRecorder.java  # Existing metrics recorder (reused for new endpoints)
└── store/
    └── InMemoryEventStore.java        # Persist TelemetryEvent records + chronological/ID retrieval

src/test/java/com/example/telemetry/
├── controller/
│   └── EventControllerTest.java       # Unit/MockMvc tests for GET /api/v1/events & /{eventId}
├── integration/
│   └── EventTelemetryIntegrationTest.java # End-to-end ingest + retrieve + observability tests
└── store/
    └── InMemoryEventStoreTest.java    # Thread-safety, ordering, filtering, and ID lookup tests
```

**Structure Decision**: Single-project Maven layout matching the existing `src/main/java/com/example/telemetry` and `src/test/java/com/example/telemetry` packages.

## Complexity Tracking

No constitution violations to justify.
