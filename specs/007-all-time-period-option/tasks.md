---

description: "Task list for All-Time Period Option for Telemetry Observability"
---

# Tasks: All-Time Period Option for Telemetry Observability

**Input**: Design documents from `/specs/007-all-time-period-option/`
**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/events-api.yaml`, `quickstart.md`

**Tests**: JUnit 5 unit, controller, and store integration tests are included per the Telemetry Service Constitution (Development Workflow & Quality Gates).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Exact file paths are included in every task description.

---

## Phase 1: Setup

**Purpose**: Verify baseline build and test health before making changes.

- [X] T001 Verify baseline compilation of main and test sources using `pom.xml` (`mvn test-compile`)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Support the `period=all` token in the core service layer so both the dashboard UI (US1) and API/store consumers (US2) can query the complete stored dataset without a rolling cutoff.

**⚠️ CRITICAL**: User Story 1 and User Story 2 depend on this service-level period resolution.

- [X] T002 Add `ALL_TIME_PERIOD = "all"` support in `resolveCutoff` (returning `null` cutoff without defaulting to `1d`, enforcing mutual exclusivity with `since`, and listing `1h, 1d, 10d, 30d, all` in invalid-period error messages) in `src/main/java/com/example/telemetry/service/EventIngestionService.java`

**Checkpoint**: `EventIngestionService` accepts `period=all`, returns `since = null` for unbounded queries, and rejects `period=all` combined with `since`.

---

## Phase 3: User Story 1 - Select "All Time" in Dashboard Time Period Selector (Priority: P1) 🎯 MVP

**Goal**: Add the `All Time` option to the dashboard's global Time Period Selector while keeping `1 Day` as the default and preserving selection across reloads and pagination.

**Independent Test**: Load `/` in a browser or via `MockMvc`, verify `1 Day` is selected by default and `All Time` (`value="all"`) is present, select `All Time`, and confirm `GET /api/v1/events?view=dashboard&period=all&page=0` updates all widgets and preserves the selection on Reload/pagination.

### Implementation for User Story 1

- [X] T003 [P] [US1] Add `<option value="all">All Time</option>` to `#period-select` (keeping `1d` selected by default) in `src/main/resources/static/index.html`
- [X] T004 [P] [US1] Add `"all": "all time"` to `PERIOD_LABELS` and ensure `state.period` preserves `"all"` across Reload and Error Event Log pagination in `src/main/resources/static/app.js`

**Checkpoint**: User Story 1 is functional and independently testable in the dashboard UI.

---

## Phase 4: User Story 2 - Unbounded Event Retrieval for Complete Dataset (Priority: P1)

**Goal**: Verify and test complete-dataset retrieval for `period=all` across `EventIngestionService`, `EventController` (`GET /api/v1/events`), `InMemoryEventStore`, and `PostgresEventStore`, including events older than 30 days, `400 Bad Request` conflict handling, and mandatory observability signals.

**Independent Test**: Store events timestamped >30 days ago, 15 days ago, and 1 hour ago; verify `GET /api/v1/events?view=dashboard&period=all` and `GET /api/v1/events?period=all` include all records, and `GET /api/v1/events?period=all&since=...` returns HTTP `400` with `errorCode` and `errorMessage`.

### Tests for User Story 2

- [X] T005 [P] [US2] Add JUnit 5 unit tests for `period=all` (`getEvents` and `getDashboard` returning `since=null` and `period="all"`) and `period=all` + `since` conflict rejection in `src/test/java/com/example/telemetry/service/EventIngestionServiceTest.java`
- [X] T006 [P] [US2] Add JUnit 5 integration tests for `GET /api/v1/events?period=all`, `GET /api/v1/events?view=dashboard&period=all`, HTTP `400` (`errorCode`, `errorMessage`) on `period=all&since=...`, and latency timer / tagged counter / `traceId` log verification in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`
- [X] T007 [P] [US2] Add JUnit 5 tests verifying `since == null` includes events older than 30 days in `getEventsSince` and `getDashboardSummary` in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`
- [X] T008 [P] [US2] Add JUnit 5 PostgreSQL integration tests verifying `since == null` includes events older than 30 days in `getEventsSince` and `getDashboardSummary` in `src/test/java/com/example/telemetry/store/PostgresEventStoreIntegrationTest.java`

**Checkpoint**: All backend API, service, and storage tests for `period=all` pass independently.

---

## Phase 5: User Story 3 - Meaningful Empty States for All-Time View (Priority: P2)

**Goal**: Display clean, time-agnostic empty-state messages in dashboard widgets when `All Time` is selected and no matching events exist.

**Independent Test**: With zero events (or zero errors / zero timed operations) in storage, select `All Time` in the dashboard and verify widgets display `"No user activity recorded."`, `"No timed operations recorded."`, and `"No errors recorded."` instead of `"in the last ..."`.

### Implementation for User Story 3

- [X] T009 [US3] Update empty-state message rendering in `renderTopUsers`, `renderSlowestOperations`, and `renderErrors` to omit `"in the last ..."` when `state.period === "all"` in `src/main/resources/static/app.js`

**Checkpoint**: All three user stories are complete and independently testable.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Synchronize project documentation per Constitution and run full validation.

- [X] T010 [P] Document the `All Time` dashboard option and `period=all` query parameter (including mutual exclusivity with `since`) in `README.md`
- [X] T011 Run full Maven test suite (`mvn test`) and execute end-to-end validation steps from `specs/007-all-time-period-option/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — starts immediately.
- **Foundational (Phase 2)**: Depends on Phase 1 (`T001`) — blocks US1 and US2 backend behavior.
- **User Story 1 (Phase 3 - P1)**: Depends on Phase 2 (`T002`); `T003` and `T004` can run in parallel.
- **User Story 2 (Phase 4 - P1)**: Depends on Phase 2 (`T002`); `T005`, `T006`, `T007`, and `T008` can run in parallel.
- **User Story 3 (Phase 5 - P2)**: Depends on `T004` (both modify `src/main/resources/static/app.js`).
- **Polish (Phase 6)**: `T010` can run in parallel after Phase 2; `T011` runs last after all code and documentation changes are complete.

### Parallel Opportunities

- `T003` (`index.html`) and `T004` (`app.js`) in US1 modify different files and can run in parallel.
- `T005`, `T006`, `T007`, and `T008` in US2 modify four separate test files and can run in parallel.
- US1 (`T003`, `T004`) and US2 (`T005`–`T008`) can proceed in parallel once `T002` is complete.

---

## Parallel Example: User Story 2

```text
# Run all four US2 test updates in parallel:
T005: EventIngestionServiceTest.java
T006: EventControllerIntegrationTest.java
T007: InMemoryEventStoreTest.java
T008: PostgresEventStoreIntegrationTest.java
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (`T001`) and Phase 2 (`T002`).
2. Complete Phase 3 (`T003`, `T004`).
3. **STOP and VALIDATE**: Verify `All Time` appears in the dashboard dropdown and fetches `period=all`.

### Incremental Delivery

1. Setup + Foundational (`T001`–`T002`) → Service accepts `period=all`.
2. Add User Story 1 (`T003`–`T004`) → Dashboard UI supports `All Time` (MVP).
3. Add User Story 2 (`T005`–`T008`) → Full unit, controller, observability, and PostgreSQL integration test coverage.
4. Add User Story 3 (`T009`) → Polished time-agnostic empty states for `All Time`.
5. Polish (`T010`–`T011`) → Synchronized `README.md` and passing `mvn test`.
