# Tasks: Telemetry Observability Single Page Dashboard

**Input**: Design documents from `/specs/004-telemetry-observability-dashboard/`  
**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/events-dashboard-api.md`, `quickstart.md`

**Tests**: JUnit 5 unit and integration tests are included per the Telemetry Service Constitution v1.1.0 quality gates.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`, `US4`)
- Exact file paths are included in every task description.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Create the new response DTOs and static SPA asset files.

- [X] T001 Create static SPA asset files (`index.html`, `styles.css`, `app.js`) in `src/main/resources/static/`
- [X] T002 [P] Create `TopUserCount` model (`user` non-null String, `count` long) in `src/main/java/com/example/telemetry/model/TopUserCount.java`
- [X] T003 [P] Create `ErrorPageResponse` model (`content` List of `TelemetryEvent`, `page` int, `size` int fixed 5, `totalElements` long, `totalPages` int) in `src/main/java/com/example/telemetry/model/ErrorPageResponse.java`
- [X] T004 Create `DashboardResponse` model (`period` String, `since` Instant, `generatedAt` Instant, `topUsers` List of `TopUserCount`, `slowestEvents` List of `TelemetryEvent`, `errors` `ErrorPageResponse`) in `src/main/java/com/example/telemetry/model/DashboardResponse.java`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core backend time-window filtering, single-pass aggregation, query validation, and endpoint wiring required by all dashboard stories.

**⚠️ CRITICAL**: No user story UI or story-level verification can begin until this phase is complete.

- [X] T005 Implement time-windowed event filtering (`getEventsSince`) and single-pass dashboard aggregation (`getDashboardSummary` computing `topUsers` capped at 5 with `"Anonymous / Unknown"` fallback, `slowestEvents` capped at 5 with non-null `durationMs`, and `errors` paginated at size 5 sorted by `recordedAt` descending) in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T006 Implement `period` (`1h`, `1d`, `10d`, `30d`), `since` (ISO-8601 `Instant`, mutually exclusive with `period`), `view` (`dashboard` only), and `page` (`>= 0`, default `0`) validation and orchestration in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T007 Enhance `GET /api/v1/events` in `src/main/java/com/example/telemetry/controller/EventController.java` to accept optional `eventType`, `period`, `since`, `view`, and `page` query parameters, returning `DashboardResponse` when `view=dashboard` and backward-compatible `List<TelemetryEvent>` otherwise, while recording latency timers and outcome counters
- [X] T008 Handle query parameter type mismatch (`MethodArgumentTypeMismatchException`) in `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java` to return standardized `ErrorResponse` (`VALIDATION_ERROR`, `errorMessage`)

**Checkpoint**: Backend API supports both backward-compatible `GET /api/v1/events` and `GET /api/v1/events?view=dashboard&period=...&page=...`.

---

## Phase 3: User Story 1 - Global Dashboard Controls & Time-Window Filtering (Priority: P1) 🎯 MVP

**Goal**: Provide the sticky dashboard header with global period selector (`1 Hour`, `1 Day`, `10 Days`, `30 Days`), Reload button, Last Updated timestamp, connection status badge, and coordinated data fetching.

**Independent Test**: Load `http://localhost:8080/`, switch periods between `1 Hour`, `1 Day`, `10 Days`, and `30 Days`, and click `Reload`; verify a single `GET /api/v1/events?view=dashboard` request is issued and all dashboard state updates synchronously.

### Tests for User Story 1

- [X] T009 [P] [US1] Add unit tests for `period` (`1h`, `1d`, `10d`, `30d`), `since` parsing, mutual exclusivity, invalid `view`, and negative `page` validation in `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`
- [X] T010 [P] [US1] Add integration tests for `GET /api/v1/events` (`period`, `since`, `view=dashboard`, backward-compatible list mode, `VALIDATION_ERROR` JSON payloads, `traceId`/`spanId` logs, metrics, and `GET /` static index) in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

### Implementation for User Story 1

- [X] T011 [US1] Build sticky header bar (title "Spec Kit Telemetry Observability", connection status badge, period dropdown defaulting to `1 Day`, Last Updated timestamp, Reload button) and 2-row responsive dashboard grid shell in `src/main/resources/static/index.html` and `src/main/resources/static/styles.css`
- [X] T012 [US1] Implement global state management, `GET /api/v1/events?view=dashboard&period=...&page=...` fetch client, loading state indicator, dismissible error banner with Retry, and Last Updated timestamp updates in `src/main/resources/static/app.js`

**Checkpoint**: User Story 1 is functional and independently testable.

---

## Phase 4: User Story 2 - Top 5 Active Contributors Visualization (Priority: P1)

**Goal**: Render the Top 5 Most Active Users ranked by event count within the selected time window with `"Anonymous / Unknown"` fallback for missing/null users.

**Independent Test**: Ingest events for 7 distinct `metadata.user` values plus null/missing user events; verify only the top 5 users render in descending order with proportional bars.

### Tests for User Story 2

- [X] T013 [P] [US2] Add unit tests for `topUsers` grouping, `"Anonymous / Unknown"` fallback for null/missing/blank `metadata.user`, deterministic tie-breaking, and top-5 cap in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`

### Implementation for User Story 2

- [X] T014 [US2] Implement Top 5 Active Users horizontal bar chart / ranked leaderboard rendering with proportional progress bars, `"Anonymous / Unknown"` fallback, and empty-state message in `src/main/resources/static/app.js` and `src/main/resources/static/styles.css`

**Checkpoint**: User Stories 1 and 2 work independently and together.

---

## Phase 5: User Story 3 - Paginated Error Event Log (Priority: P1)

**Goal**: Display a paginated (5 rows/page) table of `ERROR`-severity events ordered newest-first with all 10 required columns and expandable error message details.

**Independent Test**: Ingest 12 `ERROR` events and 20 `INFO` events; verify only the 12 `ERROR` events appear, sorted newest-first, paginated at 5 rows/page with working `Previous`/`Next` controls and expandable error details.

### Tests for User Story 3

- [X] T015 [P] [US3] Add unit and integration tests for `errors` filtering (`severity == ERROR`), `recordedAt` descending sort, and 5-row pagination (`page`, `totalElements`, `totalPages`) in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java` and `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

### Implementation for User Story 3

- [X] T016 [US3] Implement Error Event Log table rendering all 10 required columns (`recordedAt`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`, `metadata.error`) with `—` placeholders and empty-state message in `src/main/resources/static/app.js` and `src/main/resources/static/styles.css`
- [X] T017 [US3] Implement error message truncation with expandable detail popover/modal and `Page X of Y` (`Previous` / `Next`) 5-item pagination controls in `src/main/resources/static/index.html`, `src/main/resources/static/app.js`, and `src/main/resources/static/styles.css`

**Checkpoint**: User Stories 1, 2, and 3 are all independently functional.

---

## Phase 6: User Story 4 - Top 5 Slowest Operations (Latency Bottlenecks) (Priority: P2)

**Goal**: Display the Top 5 Longest-Running Operations ranked by `durationMs` descending with cleanly formatted durations and all 9 required fields.

**Independent Test**: Ingest events with varying `durationMs` values (including null/missing); verify only the top 5 numeric `durationMs` events appear in descending order with all 9 columns readable.

### Tests for User Story 4

- [X] T018 [P] [US4] Add unit and integration tests for `slowestEvents` ranking (`durationMs` descending, excluding null `durationMs`, top-5 cap) and 50,000-event aggregation latency (< 300ms) in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`

### Implementation for User Story 4

- [X] T019 [US4] Implement Top 5 Slowest Operations table with formatted `durationMs` (`1,420 ms` / `1.42 s`), all 9 required fields (`durationMs`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`), `—` placeholders, and empty-state message in `src/main/resources/static/app.js` and `src/main/resources/static/styles.css`

**Checkpoint**: All 4 user stories are independently functional.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Documentation synchronization and end-to-end verification.

- [X] T020 [P] Update root `README.md` to document the `/` Single Page Dashboard, `GET /api/v1/events` query parameters (`period`, `since`, `view=dashboard`, `page`), and quickstart usage
- [X] T021 Run full Maven test suite (`mvn test`) and verify `specs/004-telemetry-observability-dashboard/quickstart.md` scenarios

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — starts immediately.
- **Foundational (Phase 2)**: Depends on Phase 1 (`T002`, `T003`, `T004`) — blocks all user story phases.
- **User Stories (Phases 3–6)**: All depend on Phase 2 completion. `US1` establishes the SPA shell and fetch loop; `US2`, `US3`, and `US4` plug into `app.js` / `styles.css` and can be developed in parallel after `T011`/`T012` or sequentially in priority order (`US1` → `US2` → `US3` → `US4`).
- **Polish (Phase 7)**: Depends on all user stories completing.

### Parallel Opportunities

- `T002` and `T003` can run in parallel with `T001`.
- `T009` and `T010` can run in parallel.
- `T013`, `T015`, `T018`, and `T020` can run in parallel across different test/doc files once Phase 2 is complete.

---

## Implementation Strategy

### MVP First (User Story 1 + Core Dashboard Backend)

1. Complete Phase 1 (Setup DTOs & static files) and Phase 2 (Backend filtering & aggregation).
2. Complete Phase 3 (US1: Header controls, period selector, Reload, error banner).
3. Validate `GET /api/v1/events?view=dashboard` and `http://localhost:8080/` independently.

### Incremental Delivery

1. Add Phase 4 (US2: Top 5 Active Users) → validate independently.
2. Add Phase 5 (US3: Paginated Error Event Log) → validate independently.
3. Add Phase 6 (US4: Top 5 Slowest Operations) → validate independently.
4. Complete Phase 7 (`README.md` sync & full `mvn test` verification).
