# Tasks: Event Store Persistence & Retrieval

**Input**: Design documents from `/specs/002-event-retrieval-api/`
**Prerequisites**: `plan.md` (required), `spec.md` (required for user stories), `research.md`, `data-model.md`, `contracts/openapi.yaml`, `quickstart.md`

**Tests**: Included per the Telemetry Service Constitution Quality Gates (JUnit 5 tests verifying functional behavior, JSON success/error payloads with `errorCode`/`errorMessage`, trace/span log correlation, latency timers, and tagged success/error counters).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Verify baseline build and test health before applying changes

- [X] T001 Verify baseline project build and existing tests pass with `mvn test` in `pom.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Persist full `TelemetryEvent` records in `InMemoryEventStore` upon ingestion (required by all retrieval user stories)

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T002 Enhance `InMemoryEventStore` in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java` to retain every validated `TelemetryEvent` in a thread-safe `ConcurrentLinkedDeque<TelemetryEvent>` (unbounded, chronological ingestion order) and `ConcurrentHashMap<String, TelemetryEvent>` (keyed by `eventId`) inside `record(TelemetryEvent)`, alongside existing `totalEvents` and `countsByTypeAndSeverity`
- [X] T003 [P] Add unit and concurrency tests for `record(TelemetryEvent)` persistence (verifying all 8 fields: `eventId`, `eventType`, `sourceService`, `severity`, `durationMs`, `metadata`, `traceId`, `recordedAt` are retained under concurrent writes) in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`

**Checkpoint**: Foundation ready — `TelemetryEvent` instances are persisted on ingestion; user story implementation can now begin.

---

## Phase 3: User Story 1 - List All Stored Telemetry Events (Priority: P1) 🎯 MVP

**Goal**: Allow consumers to retrieve all persisted `TelemetryEvent` records in chronological ingestion order via `GET /api/v1/events`.

**Independent Test**: Ingest multiple events with distinct `metadata` payloads via `POST /api/v1/events`, call `GET /api/v1/events`, and verify all events are returned in chronological order with complete fields; verify an empty store returns `[]`.

### Implementation for User Story 1

- [X] T004 [US1] Add `getAllEvents()` returning an immutable `List<TelemetryEvent>` snapshot in chronological ingestion order in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T005 [US1] Add `getEvents(String eventType)` (handling `null` / unfiltered case by returning `eventStore.getAllEvents()` with structured info logging) in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T006 [US1] Expose `GET /api/v1/events` returning `ResponseEntity<List<TelemetryEvent>>` with `TelemetryMetricsRecorder.recordEndpointOutcome("/api/v1/events", "success", "NONE", ...)` and structured request logging in `src/main/java/com/example/telemetry/controller/EventController.java`

### Tests for User Story 1

- [X] T007 [P] [US1] Add unit tests for `getAllEvents()` and `getEvents(null)` (empty store and populated chronological snapshot) in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java` and `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`
- [X] T008 [P] [US1] Add integration tests for `GET /api/v1/events` (empty store returns `200 []`, populated store returns full `TelemetryEvent` JSON array with `metadata`, custom latency timer, and `telemetry_api_requests_total` success counter) in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: User Story 1 is fully functional and testable independently (MVP complete).

---

## Phase 4: User Story 2 - Filter Stored Events by Event Type (Priority: P2)

**Goal**: Allow consumers to filter retrieved events by exact `eventType` via `GET /api/v1/events?eventType=...`, rejecting blank or whitespace-only values with `400 VALIDATION_ERROR`.

**Independent Test**: Ingest events of multiple types, call `GET /api/v1/events?eventType=<type>` and verify only matching events are returned; call with an unmatched type to verify `[]`; call with blank/whitespace `eventType` to verify HTTP `400` with `errorCode = "VALIDATION_ERROR"`.

### Implementation for User Story 2

- [X] T009 [US2] Add `getEventsByType(String eventType)` returning an immutable `List<TelemetryEvent>` snapshot matching `eventType` (exact match, chronological order) in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T010 [US2] Update `getEvents(String eventType)` in `src/main/java/com/example/telemetry/service/EventIngestionService.java` to reject blank/whitespace-only non-null `eventType` with `IllegalArgumentException("eventType filter must not be blank")` and otherwise delegate to `eventStore.getEventsByType(eventType)`
- [X] T011 [US2] Add `@ExceptionHandler(IllegalArgumentException.class)` in `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java` returning HTTP `400 Bad Request` with `ErrorResponse` (`errorCode = "VALIDATION_ERROR"`, `errorMessage`) and recording `VALIDATION_ERROR` metrics
- [X] T012 [US2] Add `@RequestParam(required = false) String eventType` parameter to `GET /api/v1/events` and pass it to `eventIngestionService.getEvents(eventType)` in `src/main/java/com/example/telemetry/controller/EventController.java`

### Tests for User Story 2

- [X] T013 [P] [US2] Add integration tests for `GET /api/v1/events?eventType=...` (exact match returns matching events, non-matching returns `200 []`, blank/whitespace `eventType` returns `400` with `errorCode = "VALIDATION_ERROR"` and increments error counter) in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: User Stories 1 and 2 both work independently.

---

## Phase 5: User Story 3 - Retrieve a Single Event by Identifier (Priority: P3)

**Goal**: Allow consumers to look up a single `TelemetryEvent` by `eventId` via `GET /api/v1/events/{eventId}`, returning `404 EVENT_NOT_FOUND` when absent.

**Independent Test**: Ingest an event, capture its `eventId`, call `GET /api/v1/events/{eventId}` and verify HTTP `200` with the full `TelemetryEvent` JSON; call with an unknown ID and verify HTTP `404` with `errorCode = "EVENT_NOT_FOUND"`.

### Implementation for User Story 3

- [X] T014 [P] [US3] Create `EventNotFoundException` in `src/main/java/com/example/telemetry/exception/EventNotFoundException.java`
- [X] T015 [P] [US3] Add `findById(String eventId)` returning `Optional<TelemetryEvent>` from `eventsById` in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T016 [US3] Add `getEventById(String eventId)` returning `TelemetryEvent` or throwing `EventNotFoundException` in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T017 [US3] Add `@ExceptionHandler(EventNotFoundException.class)` in `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java` returning HTTP `404 Not Found` with `ErrorResponse` (`errorCode = "EVENT_NOT_FOUND"`, `errorMessage`) and recording `EVENT_NOT_FOUND` metrics using normalized endpoint tag `"/api/v1/events/{eventId}"`
- [X] T018 [US3] Expose `GET /api/v1/events/{eventId}` returning `ResponseEntity<TelemetryEvent>` with `TelemetryMetricsRecorder.recordEndpointOutcome("/api/v1/events/{eventId}", "success", "NONE", ...)` and structured request logging in `src/main/java/com/example/telemetry/controller/EventController.java`

### Tests for User Story 3

- [X] T019 [P] [US3] Add integration tests for `GET /api/v1/events/{eventId}` (valid `eventId` returns `200` with complete `TelemetryEvent` JSON; unknown `eventId` returns `404` with `errorCode = "EVENT_NOT_FOUND"`, `errorMessage`, and increments error counter) in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: All user stories (US1, US2, US3) are independently functional and tested.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Verify observability isolation and end-to-end validation across all new endpoints

- [X] T020 [P] Add OTLP/metrics resilience tests for `GET /api/v1/events` and `GET /api/v1/events/{eventId}` verifying telemetry failures never degrade API responses in `src/test/java/com/example/telemetry/controller/OtlpResilienceIntegrationTest.java`
- [X] T021 Run full Maven test suite (`mvn test`) and verify all scenarios in `specs/002-event-retrieval-api/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately
- **Foundational (Phase 2)**: Depends on Setup (Phase 1) — **BLOCKS** all user stories
- **User Story 1 (Phase 3)**: Depends on Foundational (Phase 2)
- **User Story 2 (Phase 4)**: Depends on Foundational (Phase 2) and extends `GET /api/v1/events` from US1
- **User Story 3 (Phase 5)**: Depends on Foundational (Phase 2) — independent of US1/US2
- **Polish (Phase 6)**: Depends on US1, US2, and US3 completion

### Parallel Opportunities

- **Phase 2**: `T003` can be drafted in parallel with `T002` (different files)
- **Phase 3 (US1)**: `T007` and `T008` test tasks can run in parallel after `T004`–`T006`
- **Phase 5 (US3)**: `T014` (`EventNotFoundException`) and `T015` (`findById`) can run in parallel; US3 as a whole can run in parallel with US1/US2 once Phase 2 is complete
- **Phase 6**: `T020` can run in parallel before final `T021` verification

### Implementation Strategy

- **MVP First**: Complete Phase 1 → Phase 2 → Phase 3 (US1) and validate `GET /api/v1/events` independently.
- **Incremental Delivery**: Add Phase 4 (US2 `eventType` filtering + validation) → Phase 5 (US3 `GET /api/v1/events/{eventId}`) → Phase 6 (resilience & full test run).
