---

description: "Task list for removing Top 5 Slowest Operations from Spec Kit Telemetry Observability dashboard"
---

# Tasks: Remove Top 5 Slowest Operations from Dashboard

**Input**: Design documents from `/specs/009-remove-slowest-operations/`
**Prerequisites**: `plan.md` (required), `spec.md` (required), `research.md`, `data-model.md`, `contracts/dashboard-api.md`, `quickstart.md`

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Confirm baseline build compiles cleanly before making changes

- [X] T001 Verify baseline compilation with `mvn test-compile` in `pom.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: No foundational infrastructure changes required — existing Spring Boot, PostgreSQL/Flyway, and static SPA infrastructure remain in place.

**Checkpoint**: Foundation ready — user story implementation can begin immediately.

---

## Phase 3: User Story 1 - Dashboard Without Slowest Operations Widget (Priority: P1) 🎯 MVP

**Goal**: Remove the "Top 5 Slowest Operations" card from the dashboard UI and adjust the upper grid layout so Top 5 Active Users, Feature Execution Summary, and Error Event Log render cleanly across desktop and mobile viewports.

**Independent Test**: Load `http://localhost:8080/` in a browser, confirm no "Top 5 Slowest Operations" card, heading, or empty-state placeholder appears, and verify Top 5 Active Users, Feature Execution Summary, and Error Event Log update cleanly across all period options (`1h`, `1d`, `7d`, `30d`, `All Time`) and desktop/mobile widths.

### Implementation for User Story 1

- [X] T002 [P] [US1] Remove the `<article class="card card-slowest">` widget block (`#slowest-window-badge`, `#slowest-body`, and "Top 5 Slowest Operations" heading) in `src/main/resources/static/index.html`
- [X] T003 [P] [US1] Remove `slowestWindowBadge`, `slowestBody`, `renderSlowestOperations(events)`, and its invocation during dashboard refresh in `src/main/resources/static/app.js`
- [X] T004 [P] [US1] Update `.top-grid` from two columns (`minmax(0, 2fr) minmax(0, 3fr)`) to single column (`minmax(0, 1fr)`) and clean up any unused `.card-slowest` rules in `src/main/resources/static/styles.css`

**Checkpoint**: User Story 1 is complete and independently verifiable in the browser UI.

---

## Phase 4: User Story 2 - Dashboard Summary Projection & Documentation Alignment (Priority: P2)

**Goal**: Remove `slowestEvents` from `DashboardResponse` and both event store implementations (`InMemoryEventStore`, `PostgresEventStore`), update unit/integration tests, and synchronize `README.md` while keeping `durationMs` intact on raw `TelemetryEvent` ingestion and retrieval.

**Independent Test**: Run `mvn test` and query `GET /api/v1/events?view=dashboard`; verify `slowestEvents` is omitted while `topUsers`, `errors`, `features`, and raw event `durationMs` are preserved, and verify `README.md` no longer documents "Top 5 Slowest Operations".

### Implementation for User Story 2

- [X] T005 [US2] Remove `List<TelemetryEvent> slowestEvents` field from `src/main/java/com/example/telemetry/model/DashboardResponse.java`
- [X] T006 [US2] Update `getDashboardSummary` Javadoc to omit top 5 slowest operations in `src/main/java/com/example/telemetry/store/EventStore.java`
- [X] T007 [P] [US2] Remove `slowestEvents` sorting/filtering and `.slowestEvents(...)` builder call from `getDashboardSummary` while preserving `durationMs` on stored `TelemetryEvent` records in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T008 [P] [US2] Remove `querySlowestEvents(...)`, its call site, and `.slowestEvents(...)` builder call from `getDashboardSummary` while preserving `duration_ms` persistence and raw event queries in `src/main/java/com/example/telemetry/store/PostgresEventStore.java`
- [X] T009 [P] [US2] Update `DashboardResponse` test fixtures and add assertion that `$.slowestEvents` does not exist in `src/test/java/com/example/telemetry/controller/EventControllerTest.java`
- [X] T010 [P] [US2] Remove `$.slowestEvents` assertions and verify `$.slowestEvents` does not exist while `topUsers`, `errors`, `features`, and raw `durationMs` remain intact in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`
- [X] T011 [P] [US2] Remove `getSlowestEvents()` assertions from dashboard summary tests while preserving `topUsers`, `errors`, and `features` assertions in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`
- [X] T012 [P] [US2] Remove `getSlowestEvents()` assertions from dashboard summary tests while preserving `topUsers`, `errors`, `features`, and raw `durationMs` assertions in `src/test/java/com/example/telemetry/store/PostgresEventStoreIntegrationTest.java`
- [X] T013 [P] [US2] Remove references to "Top 5 Slowest Operations" and `slowestEvents` from dashboard descriptions and sample `GET /api/v1/events?view=dashboard` responses in `README.md`

**Checkpoint**: User Stories 1 and 2 are complete, tested, and documentation-aligned.

---

## Phase 5: Polish & Cross-Cutting Concerns

**Purpose**: End-to-end verification across test suite and runtime validation

- [X] T014 Run full Maven test suite (`mvn test`) and verify all unit and integration tests pass in `pom.xml`
- [ ] T015 Execute manual quickstart validation steps against running dashboard and `GET /api/v1/events?view=dashboard` per `specs/009-remove-slowest-operations/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — start immediately.
- **Foundational (Phase 2)**: None required.
- **User Story 1 (Phase 3)**: Can start immediately after Setup (`T002`, `T003`, `T004` are all parallelizable).
- **User Story 2 (Phase 4)**: Can run in parallel with or after User Story 1. Within US2, `T005` (`DashboardResponse`) must complete before `T007`–`T012` compile/pass; `T007`–`T013` can then run in parallel across separate files.
- **Polish (Phase 5)**: Depends on all tasks in Phases 3 and 4 completing.

### Parallel Example: User Story 1

```text
T002 [P] [US1] Remove card-slowest HTML in src/main/resources/static/index.html
T003 [P] [US1] Remove renderSlowestOperations JS in src/main/resources/static/app.js
T004 [P] [US1] Update .top-grid CSS in src/main/resources/static/styles.css
```

### Parallel Example: User Story 2 (after T005)

```text
T007 [P] [US2] Update InMemoryEventStore.java
T008 [P] [US2] Update PostgresEventStore.java
T009 [P] [US2] Update EventControllerTest.java
T010 [P] [US2] Update EventControllerIntegrationTest.java
T011 [P] [US2] Update InMemoryEventStoreTest.java
T012 [P] [US2] Update PostgresEventStoreIntegrationTest.java
T013 [P] [US2] Update README.md
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete `T001` (baseline check).
2. Complete `T002`–`T004` (UI removal + grid layout fix).
3. **STOP and VALIDATE**: Open `http://localhost:8080/` and verify the "Top 5 Slowest Operations" widget is gone and remaining cards render cleanly.

### Incremental Delivery

1. Deliver MVP (User Story 1: UI removal).
2. Deliver User Story 2 (`T005`–`T013`: backend `DashboardResponse`, stores, tests, `README.md`).
3. Run Phase 5 (`T014`–`T015`) for full regression verification.
