---

description: "Task list for implementing asynchronous event ingestion on POST /api/v1/events"
---

# Tasks: Async Event Ingestion

**Input**: Design documents from `/specs/012-async-event-ingestion/`
**Prerequisites**: `plan.md` (required), `spec.md` (required), `research.md`, `data-model.md`, `contracts/post-events-async.md`, `quickstart.md`

**Tests**: JUnit 5 tests are included per the Telemetry Service Constitution Quality Gates (functional behavior, standardized JSON success/error payloads, structured log trace correlation, custom latency timers, and tagged counters).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Configure the bounded asynchronous executor properties and Spring task executor with trace/MDC context propagation.

- [X] T001 Add `telemetry.ingestion.async` configuration properties (`core-pool-size`, `max-pool-size`, `queue-capacity`, `await-termination-seconds`) with defaults in `src/main/resources/application.yml`
- [X] T002 Create `AsyncConfig` defining the `eventIngestionExecutor` `ThreadPoolTaskExecutor` bean with `ContextPropagatingTaskDecorator`, `AbortPolicy`, `waitForTasksToCompleteOnShutdown=true`, and thread prefix `event-ingest-` in `src/main/java/com/example/telemetry/config/AsyncConfig.java`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Add standardized queue-saturation exception handling so overload rejections return `503 Service Unavailable` with `ErrorResponse` and metrics.

**⚠️ CRITICAL**: Must be complete before User Story 1 implementation begins.

- [X] T003 [P] Create `IngestionQueueFullException` runtime exception in `src/main/java/com/example/telemetry/exception/IngestionQueueFullException.java`
- [X] T004 Update `GlobalExceptionHandler` to handle `IngestionQueueFullException` returning `503 Service Unavailable` with `ErrorResponse(errorCode="QUEUE_FULL", errorMessage=...)` and recording error/endpoint metrics in `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java`

**Checkpoint**: Foundation ready — user story implementation can now begin.

---

## Phase 3: User Story 1 - Immediate Asynchronous Acceptance of Valid Events (Priority: P1) 🎯 MVP

**Goal**: `POST /api/v1/events` validates the request synchronously, submits `EventStore.record(event)` to `eventIngestionExecutor`, and returns `202 Accepted` (`eventId`, `traceId`, `status="ACCEPTED"`, `recordedAt`) immediately without waiting for persistence.

**Independent Test**: Submit a valid JSON payload to `POST /api/v1/events` with an artificially delayed `EventStore.record(event)` and verify `202 Accepted` returns immediately with `eventId`, `traceId`, `status`, and `recordedAt` while the event is persisted in the background; also verify `503 Service Unavailable` (`QUEUE_FULL`) when the bounded queue is full.

### Implementation for User Story 1

- [X] T005 [US1] Refactor `EventIngestionService.ingest(EventIngestionRequest)` to synchronously resolve `traceId`, generate `eventId` (UUID) and `recordedAt`, build immutable `TelemetryEvent` (`eventType`, `sourceService`, `severity`, optional `durationMs`, unmodifiable `metadata`), submit persistence to `eventIngestionExecutor`, translate `TaskRejectedException` to `IngestionQueueFullException`, and return `EventIngestionResponse` immediately in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T006 [US1] Verify `EventController.ingestEvent` keeps `@Valid` synchronous validation, records `telemetry_api_request_duration` and `telemetry_api_requests_total`, and returns `202 Accepted` immediately in `src/main/java/com/example/telemetry/controller/EventController.java`

### Tests for User Story 1

- [X] T007 [P] [US1] Update `EventIngestionServiceTest` to verify immediate return of `EventIngestionResponse` (`status="ACCEPTED"`, matching `eventId` and `recordedAt`), asynchronous `EventStore.record(event)` execution, and `IngestionQueueFullException` on executor rejection in `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`
- [X] T008 [P] [US1] Add integration tests in `EventControllerIntegrationTest` verifying non-blocking `202 Accepted` when `EventStore.record` is delayed, eventual persistence visibility, and `503 Service Unavailable` (`errorCode="QUEUE_FULL"`) on queue saturation in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: User Story 1 is independently functional and testable (MVP ready).

---

## Phase 4: User Story 2 - Synchronous Validation Rejection for Invalid Payloads (Priority: P1)

**Goal**: Invalid payloads (malformed JSON, missing/blank `eventType` or `sourceService`, invalid `severity` not in `INFO`/`WARN`/`ERROR`, negative `durationMs`) are rejected synchronously with `400 Bad Request` (`errorCode`, `errorMessage`) without scheduling background ingestion.

**Independent Test**: Send invalid payloads to `POST /api/v1/events` and verify `400 Bad Request` with standardized `ErrorResponse` and zero invocations of `eventIngestionExecutor` or `EventStore.record`.

### Tests for User Story 2

- [X] T009 [P] [US2] Update `EventControllerTest` to verify synchronous `400 Bad Request` responses (`VALIDATION_ERROR`, `INVALID_SEVERITY`, `MALFORMED_JSON`) never invoke `EventIngestionService.ingest` in `src/test/java/com/example/telemetry/controller/EventControllerTest.java`
- [X] T010 [P] [US2] Add integration test assertions in `EventControllerIntegrationTest` confirming invalid `POST /api/v1/events` requests increment validation error metrics and never trigger background `EventStore.record` calls in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: User Stories 1 and 2 both work independently.

---

## Phase 5: User Story 3 - Background Ingestion Observability and Failure Isolation (Priority: P2)

**Goal**: Background ingestion preserves `traceId`/`spanId` correlation in spans and structured logs, records `telemetry_events_ingested_total` and `telemetry_event_processing_duration`, and isolates `EventStore` failures by logging with trace correlation and recording `telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}`.

**Independent Test**: Submit valid events and verify background structured logs/spans carry the originating `traceId`, metrics update on completion, and a simulated `EventStore.record` exception is logged and counted under `ASYNC_INGESTION_ERROR` without failing the `202 Accepted` response.

### Implementation for User Story 3

- [X] T011 [US3] Implement background span lifecycle (`telemetry.event.ingest`), `try/catch (RuntimeException)` isolation logging `eventId`/`eventType`/`sourceService` with correlated `traceId`/`spanId`, `metricsRecorder.recordError("ASYNC_INGESTION_ERROR")`, `metricsRecorder.recordEventIngested(...)`, and `finally` `recordProcessingDuration(...)` in `src/main/java/com/example/telemetry/service/EventIngestionService.java`

### Tests for User Story 3

- [X] T012 [P] [US3] Add unit tests in `EventIngestionServiceTest` verifying background `EventStore` exception isolation, `ASYNC_INGESTION_ERROR` error counter recording, `telemetry_event_processing_duration` timer recording, and trace/span propagation in `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`
- [X] T013 [P] [US3] Add integration test in `EventControllerIntegrationTest` verifying `202 Accepted` still succeeds when background `EventStore.record` throws and `telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}` increments in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: All user stories are independently functional and verified.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Synchronize project documentation per Constitution gates and run full build/test verification.

- [X] T014 [P] Update `README.md` and affected documentation under `docs/` to document asynchronous `POST /api/v1/events` ingestion, `telemetry.ingestion.async.*` configuration properties, `503 QUEUE_FULL` overload behavior, and `ASYNC_INGESTION_ERROR` metric
- [X] T015 Run full Maven test suite (`mvn test`) and validate scenarios in `specs/012-async-event-ingestion/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — start immediately.
- **Foundational (Phase 2)**: Depends on Setup completion — blocks User Story 1.
- **User Story 1 (Phase 3 - P1)**: Depends on Phase 2.
- **User Story 2 (Phase 4 - P1)**: Depends on Phase 2 (validates sync controller/validation path, independent of async execution).
- **User Story 3 (Phase 5 - P2)**: Builds on `EventIngestionService` async worker introduced in Phase 3 (`T005`).
- **Polish (Phase 6)**: Depends on Phases 3, 4, and 5 completion.

### Parallel Opportunities

- `T003` (`IngestionQueueFullException`) can run alongside `T001`/`T002`.
- Within US1: `T007` and `T008` test files are independent and marked `[P]`.
- Within US2: `T009` and `T010` test files are independent and marked `[P]`.
- Within US3: `T012` and `T013` test files are independent and marked `[P]`.
- `T014` (docs) can run in parallel with final test verification prep before `T015`.

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1: Setup (`T001`–`T002`)
2. Complete Phase 2: Foundational (`T003`–`T004`)
3. Complete Phase 3: User Story 1 (`T005`–`T008`)
4. **STOP and VALIDATE**: Confirm `POST /api/v1/events` returns `202 Accepted` immediately while persisting in the background and returns `503 QUEUE_FULL` on overload.

### Incremental Delivery

1. Setup + Foundational → Executor and `503` overload contract ready
2. User Story 1 → Non-blocking async ingestion (MVP!)
3. User Story 2 → Verified synchronous `400 Bad Request` validation isolation
4. User Story 3 → Full background trace/span correlation, metrics, and failure isolation
5. Polish → Synchronized `README.md`/`docs/` and full `mvn test` pass
