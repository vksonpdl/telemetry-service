---

description: "Task list for Event Telemetry Service API implementation"
---

# Tasks: Event Telemetry Service API

**Input**: Design documents from `/specs/001-event-telemetry-api/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/openapi.yaml`, `quickstart.md`

**Tests**: JUnit 5 unit and integration tests are included per the project Constitution's Development Workflow & Quality Gates.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`, `US4`)
- Exact file paths are included in every task description.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Initialize the Java 17 / Spring Boot 3.4.5 Maven project, observability dependencies, configuration, and optional local Jaeger collector.

- [X] T001 Create Maven project descriptor with Java 17, Spring Boot 3.4.5, `spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `micrometer-tracing-bridge-otel`, `opentelemetry-exporter-otlp`, `micrometer-registry-prometheus`, `lombok`, and `spring-boot-starter-test` in `pom.xml`
- [X] T002 [P] Create Spring Boot application entry point in `src/main/java/com/example/telemetry/TelemetryServiceApplication.java`
- [X] T003 [P] Configure Actuator endpoints (`/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`), structured JSON logging (`traceId`, `spanId`), and env-var-configurable OTLP export (defaulting to disabled locally) in `src/main/resources/application.yml`
- [X] T004 [P] Create optional local Jaeger/OTLP collector definition exposing UI (`16686`), OTLP gRPC (`4317`), and OTLP HTTP (`4318`) in `docker-compose.yml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core shared models, thread-safe in-memory store, metrics recorder, and observability configuration required before user stories.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T005 [P] Create `Severity` enum (`INFO`, `WARN`, `ERROR`) in `src/main/java/com/example/telemetry/model/Severity.java`
- [X] T006 [P] Create `ErrorResponse` DTO (`errorCode`, `errorMessage`) in `src/main/java/com/example/telemetry/model/ErrorResponse.java`
- [X] T007 [P] Create thread-safe `InMemoryEventStore` backed by `ConcurrentHashMap<String, ConcurrentHashMap<Severity, LongAdder>>` and `LongAdder` total counter in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T008 Create `TelemetryMetricsRecorder` registering and defensively recording `telemetry_events_ingested_total` (tagged by `eventType`, `sourceService`, `severity`), `telemetry_events_errors_total` (tagged by `errorCode`), `telemetry_event_processing_duration`, and per-endpoint timers/counters (`telemetry_api_request_duration`, `telemetry_api_requests_total`) in `src/main/java/com/example/telemetry/service/TelemetryMetricsRecorder.java`
- [X] T009 [P] Create `ObservabilityConfig` for tracing/metrics beans and defensive telemetry configuration in `src/main/java/com/example/telemetry/config/ObservabilityConfig.java`

**Checkpoint**: Foundation ready — user story implementation can now begin in priority order or in parallel.

---

## Phase 3: User Story 1 - Ingest Application Events with Distributed Trace Correlation (Priority: P1) 🎯 MVP

**Goal**: Accept `POST /api/v1/events`, validate input, process inside a custom OpenTelemetry span, persist in the thread-safe in-memory store, and return `202 Accepted` with `eventId`, `traceId`, `status`, and `recordedAt`.

**Independent Test**: Send a valid JSON payload to `POST /api/v1/events` and verify `202 Accepted` with `eventId`, `traceId`, `status: "ACCEPTED"`, and `recordedAt`, plus structured logs containing `traceId` and `spanId`.

### Implementation & Tests for User Story 1

- [X] T010 [P] [US1] Create `EventIngestionRequest` DTO (`eventType` `@NotBlank`, `sourceService` `@NotBlank`, `severity` `@NotNull`, optional `durationMs` `@PositiveOrZero`, optional `metadata` `Map<String, Object>`) in `src/main/java/com/example/telemetry/model/EventIngestionRequest.java`
- [X] T011 [P] [US1] Create `TelemetryEvent` domain model (`eventId`, `eventType`, `sourceService`, `severity`, `durationMs`, `metadata`, `traceId`, `recordedAt`) in `src/main/java/com/example/telemetry/model/TelemetryEvent.java`
- [X] T012 [P] [US1] Create `EventIngestionResponse` DTO (`eventId`, `traceId`, `status`, `recordedAt`) in `src/main/java/com/example/telemetry/model/EventIngestionResponse.java`
- [X] T013 [US1] Implement `EventIngestionService` processing events inside custom span `telemetry.event.ingest`, recording to `InMemoryEventStore`, recording `telemetry_events_ingested_total` and `telemetry_event_processing_duration`, and emitting structured logs with `traceId`/`spanId` in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T014 [US1] Implement `POST /api/v1/events` returning `202 Accepted` and recording endpoint latency timer and success counter in `src/main/java/com/example/telemetry/controller/EventController.java`
- [X] T015 [P] [US1] Write JUnit 5 unit tests for `EventIngestionService` (custom span execution, store update, metric recording) in `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`

**Checkpoint**: User Story 1 is functional and independently testable as the MVP.

---

## Phase 4: User Story 2 - Reject Invalid Event Payloads with Standardized Errors (Priority: P1)

**Goal**: Return `400 Bad Request` with standardized `{ "errorCode", "errorMessage" }` for missing/blank required fields, invalid `severity` values, negative `durationMs`, or malformed JSON, while recording `telemetry_events_errors_total` tagged by `errorCode`.

**Independent Test**: Send payloads with missing `eventType`, invalid `severity`, negative `durationMs`, or malformed JSON to `POST /api/v1/events` and verify `400 Bad Request` with `errorCode` and `errorMessage`.

### Implementation & Tests for User Story 2

- [X] T016 [US2] Implement `GlobalExceptionHandler` (`@RestControllerAdvice`) handling `MethodArgumentNotValidException` (`VALIDATION_ERROR`), `HttpMessageNotReadableException` (`INVALID_SEVERITY` / `MALFORMED_JSON`), and fallback `Exception` (`INTERNAL_ERROR`), returning `ErrorResponse` and recording `telemetry_events_errors_total` and endpoint error counters in `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java`
- [X] T017 [P] [US2] Write JUnit 5 integration tests for missing required fields, invalid `severity`, negative `durationMs`, and malformed JSON returning `400 Bad Request` with `errorCode` and `errorMessage` in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: User Stories 1 and 2 both work independently with full validation and error metrics.

---

## Phase 5: User Story 3 - Query Aggregated Event Summary (Priority: P2)

**Goal**: Expose `GET /api/v1/events/summary` returning `200 OK` with `totalEvents` and `byEventType` grouped by `eventType` and `severity` from `InMemoryEventStore`.

**Independent Test**: Ingest events across multiple `eventType` and `severity` values (including concurrently) and verify `GET /api/v1/events/summary` returns accurate grouped counts; verify empty state returns `totalEvents: 0`, `byEventType: {}`.

### Implementation & Tests for User Story 3

- [X] T018 [P] [US3] Create `EventSummaryResponse` DTO (`totalEvents`, `byEventType`) in `src/main/java/com/example/telemetry/model/EventSummaryResponse.java`
- [X] T019 [US3] Add `GET /api/v1/events/summary` endpoint returning thread-safe aggregated snapshot and recording endpoint latency timer and success counter in `src/main/java/com/example/telemetry/controller/EventController.java`
- [X] T020 [P] [US3] Write JUnit 5 concurrency and aggregation unit tests for `InMemoryEventStore` in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`
- [X] T021 [P] [US3] Add JUnit 5 integration tests for `GET /api/v1/events/summary` (empty store and multi-event aggregation) in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: User Stories 1, 2, and 3 are independently functional and tested.

---

## Phase 6: User Story 4 - Observe Service Health, Custom Metrics, and OTLP Telemetry (Priority: P2)

**Goal**: Verify `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`, structured logs containing `traceId` and `spanId`, and resilient API behavior when OTLP export points to an unreachable collector.

**Independent Test**: Query `/actuator/health`, `/actuator/metrics`, and `/actuator/prometheus` to verify custom `telemetry_*` metrics, verify logs contain `traceId`/`spanId`, and verify API endpoints succeed when OTLP export is enabled against an unreachable port.

### Tests & Verification for User Story 4

- [X] T022 [P] [US4] Add JUnit 5 integration tests verifying `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus` (`telemetry_events_ingested_total`, `telemetry_events_errors_total`, `telemetry_event_processing_duration`), and structured log `traceId`/`spanId` output in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`
- [X] T023 [P] [US4] Add JUnit 5 integration test verifying `POST /api/v1/events` and `GET /api/v1/events/summary` succeed when OTLP export is enabled against an unreachable collector endpoint in `src/test/java/com/example/telemetry/controller/OtlpResilienceIntegrationTest.java`

**Checkpoint**: All 4 user stories are complete and verified.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Final build, test, and end-to-end validation.

- [X] T024 Run full Maven test suite (`mvn test`) and verify all JUnit 5 tests pass
- [X] T025 Validate `specs/001-event-telemetry-api/quickstart.md` scenarios against the running service

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — start immediately.
- **Foundational (Phase 2)**: Depends on Setup (`T001`–`T004`) — BLOCKS all user stories.
- **User Story 1 (Phase 3, P1)**: Depends on Foundational (`T005`–`T009`).
- **User Story 2 (Phase 4, P1)**: Depends on Foundational (`T005`–`T009`) and `EventController` / `EventIngestionRequest` from US1 (`T010`, `T014`).
- **User Story 3 (Phase 5, P2)**: Depends on Foundational (`T005`–`T009`) and `EventController` (`T014`).
- **User Story 4 (Phase 6, P2)**: Depends on US1, US2, and US3 endpoints and metrics being wired.
- **Polish (Phase 7)**: Depends on all user story phases completing.

### Parallel Opportunities

- **Phase 1**: `T002`, `T003`, `T004` can run in parallel after or alongside `T001`.
- **Phase 2**: `T005`, `T006`, `T007`, `T009` can run in parallel; `T008` follows `T005`.
- **Phase 3 (US1)**: `T010`, `T011`, `T012` can run in parallel; `T015` can run in parallel once `T013` signature is defined.
- **Phase 5 (US3)**: `T018`, `T020` can run in parallel.
- **Phase 6 (US4)**: `T022` and `T023` can run in parallel.

---

## Parallel Example: User Story 1

```text
T010 [P] [US1] EventIngestionRequest in src/main/java/com/example/telemetry/model/EventIngestionRequest.java
T011 [P] [US1] TelemetryEvent in src/main/java/com/example/telemetry/model/TelemetryEvent.java
T012 [P] [US1] EventIngestionResponse in src/main/java/com/example/telemetry/model/EventIngestionResponse.java
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (Setup) and Phase 2 (Foundational).
2. Complete Phase 3 (User Story 1 — `POST /api/v1/events` with custom span, store, and metrics).
3. Validate MVP independently before adding error handling, summary endpoint, and OTLP resilience tests.

### Incremental Delivery

1. Setup + Foundational → Core project builds cleanly.
2. User Story 1 → Event ingestion with OpenTelemetry span & traceId (MVP).
3. User Story 2 → Standardized `400 Bad Request` error handling & error counters.
4. User Story 3 → `GET /api/v1/events/summary` thread-safe aggregation.
5. User Story 4 → Actuator/Prometheus & OTLP unreachable-collector resilience tests.
6. Polish → Full `mvn test` and quickstart validation.
