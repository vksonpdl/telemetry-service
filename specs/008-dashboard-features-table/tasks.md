# Tasks: Spec Kit Feature Execution Summary Table

**Input**: Design documents from `/specs/008-dashboard-features-table/`  
**Prerequisites**: [plan.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/008-dashboard-features-table/plan.md), [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/008-dashboard-features-table/spec.md), [research.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/008-dashboard-features-table/research.md), [data-model.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/008-dashboard-features-table/data-model.md), [dashboard-features-api.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/008-dashboard-features-table/contracts/dashboard-features-api.md)

**Tests**: Included per Project Constitution (JUnit 5 tests required for REST endpoints, service operations, and stores).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Verify baseline project build and test environment before implementing changes.

- [X] T001 Verify baseline compilation and test readiness by running `mvn test-compile` in repository root

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core DTOs and `EventStore` interface extensions required by all user stories.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 [P] Create immutable `FeatureExecutionSummary` projection (`feature` non-null, `users` non-null sorted list, `agents` non-null sorted list, `status` `"Completed"` or `"In Progress"`, `totalDurationMs >= 0`, `commandCount >= 1`, `lastExecution` `Instant`) in `src/main/java/com/example/telemetry/model/FeatureExecutionSummary.java`
- [X] T003 [P] Create immutable `FeatureSummaryPageResponse` paginated wrapper (`content`, `page >= 0`, `size = 5`, `totalElements >= 0`, `totalPages`) in `src/main/java/com/example/telemetry/model/FeatureSummaryPageResponse.java`
- [X] T004 Extend `DashboardResponse` with `FeatureSummaryPageResponse features` in `src/main/java/com/example/telemetry/model/DashboardResponse.java`
- [X] T005 Add `int FEATURE_PAGE_SIZE = 5` and `getDashboardSummary(Instant since, String periodLabel, int page, int featurePage)` (with 3-arg default delegating `featurePage = 0`) in `src/main/java/com/example/telemetry/store/EventStore.java`

**Checkpoint**: Foundation ready — user story implementation can now begin.

---

## Phase 3: User Story 1 - View Aggregated Feature Execution Summary (Priority: P1) 🎯 MVP

**Goal**: Group telemetry events by `metadata.feature` (falling back to `"Unspecified"`), derive `Completed`/`In Progress` status, compute distinct users/agents, total `durationMs`, command count, and latest `recordedAt`, sort descending by `lastExecution`, and render the 8-column numbered table in the dashboard UI.

**Independent Test**: Ingest events for multiple features (plus an event without `metadata.feature`), load the dashboard, and verify each feature row displays accurate `#`, `Feature`, `Users`, `Agents`, `Status`, `Execution Time`, `Commands Executed`, and `Last Execution` sorted newest-first.

### Implementation for User Story 1

- [X] T006 [P] [US1] Implement in-memory feature grouping (`"Unspecified"` for null/missing/blank `metadata.feature`), distinct sorted `users` and `agents`, deterministic `Completed`/`In Progress` status (`eventType = "SPECKIT_IMPLEMENT"` and `severity = "INFO"` on max `recordedAt`), `SUM(durationMs)` with null as `0`, `commandCount`, and `lastExecution` descending sort in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java`
- [X] T007 [P] [US1] Implement PostgreSQL feature grouping (`COALESCE(NULLIF(BTRIM(metadata->>'feature'), ''), 'Unspecified')`), distinct sorted `users` and `agents`, deterministic `Completed`/`In Progress` status on max `recorded_at`, `SUM(COALESCE(duration_ms, 0))`, `COUNT(*)`, and `lastExecution` descending sort in `src/main/java/com/example/telemetry/store/PostgresEventStore.java`
- [X] T008 [US1] Add the **Feature Execution Summary** card section with header, total features pill, and table container in `src/main/resources/static/index.html`
- [X] T009 [US1] Implement `renderFeatures()` with 8 columns (`#`, `Feature`, `Users`, `Agents`, `Status`, `Execution Time`, `Commands Executed`, `Last Execution`), `—` fallback for empty lists, empty-state message, and `Completed` / `In Progress` badge styles in `src/main/resources/static/app.js` and `src/main/resources/static/styles.css`

### Tests for User Story 1

- [X] T010 [P] [US1] Add JUnit 5 unit tests for feature grouping, `"Unspecified"` fallback, distinct sorted `users`/`agents`, `Completed`/`In Progress` status derivation (including same-timestamp tie-break), null `durationMs` handling, and descending `lastExecution` order in `src/test/java/com/example/telemetry/store/InMemoryEventStoreTest.java`
- [X] T011 [P] [US1] Add PostgreSQL integration tests verifying SQL feature aggregation, `"Unspecified"` grouping, and status derivation in `src/test/java/com/example/telemetry/store/PostgresEventStoreIntegrationTest.java`

**Checkpoint**: User Story 1 is functional and independently testable.

---

## Phase 4: User Story 2 - Navigate Paginated Feature Rows (Priority: P2)

**Goal**: Support independent 5-row-per-page pagination (`featurePage`) for the Feature Execution Summary table on the backend and in the dashboard UI with continuous row numbering across pages.

**Independent Test**: Ingest 12 distinct features, verify `featurePage=0` returns 5 rows (`#1`–`#5`, `Page 1 of 3`), clicking `Next` loads `featurePage=1` (`#6`–`#10`, `Page 2 of 3`), and negative `featurePage` returns `400 Bad Request` with `errorCode` and `errorMessage`.

### Implementation for User Story 2

- [X] T012 [US2] Add `featurePage` validation (`featurePage < 0` throws `IllegalArgumentException`) and 4-arg `getDashboard(String period, String since, int page, int featurePage)` overload in `src/main/java/com/example/telemetry/service/EventIngestionService.java`
- [X] T013 [US2] Add optional `@RequestParam(required = false, defaultValue = "0") int featurePage` to `GET /api/v1/events` (`view=dashboard`) in `src/main/java/com/example/telemetry/controller/EventController.java`
- [X] T014 [US2] Implement `featurePage` slicing (`FEATURE_PAGE_SIZE = 5`, `totalElements`, `totalPages`) in `src/main/java/com/example/telemetry/store/InMemoryEventStore.java` and SQL `LIMIT ? OFFSET ?` + total group count in `src/main/java/com/example/telemetry/store/PostgresEventStore.java`
- [X] T015 [US2] Add pagination footer (`Page X of Y`, `Previous`, `Next`) to the Feature Execution Summary card in `src/main/resources/static/index.html` and wire `state.featurePage`, button handlers, boundary disabled states, and cross-page row numbering (`page * size + index + 1`) in `src/main/resources/static/app.js`

### Tests for User Story 2

- [X] T016 [P] [US2] Add MockMvc tests for `featurePage` query parameter, multi-page `features` slice metadata, and `400 Bad Request` JSON error (`errorCode`, `errorMessage`) on negative `featurePage` in `src/test/java/com/example/telemetry/controller/EventControllerTest.java`

**Checkpoint**: User Stories 1 and 2 both work independently.

---

## Phase 5: User Story 3 - Synchronize with Global Time Period and Refresh Controls (Priority: P2)

**Goal**: Ensure the Feature Execution Summary table updates synchronously with the global Time Period Selector (`1h`, `1d`, `10d`, `30d`, `all`) and Manual Refresh button, resetting `featurePage` to `0` on period change.

**Independent Test**: Switch the global Time Period Selector and click Reload; verify `GET /api/v1/events?view=dashboard&period=...&featurePage=...` updates the Feature Execution Summary table alongside all existing widgets.

### Implementation for User Story 3

- [X] T017 [US3] Reset `state.featurePage = 0` when the global Time Period Selector changes and include `featurePage` in `fetchDashboard()` requests in `src/main/resources/static/app.js`

### Tests for User Story 3

- [X] T018 [P] [US3] Add integration tests verifying `GET /api/v1/events?view=dashboard&period=...&featurePage=...` filters feature groups by `recordedAt` window and returns synchronized `features` alongside `topUsers`, `slowestEvents`, and `errors` in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

**Checkpoint**: All user stories are independently functional and synchronized.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Synchronized documentation and full test suite verification.

- [X] T019 [P] Update `README.md` to document the `featurePage` query parameter, `features` response field on `GET /api/v1/events?view=dashboard`, and the Feature Execution Summary dashboard table
- [X] T020 Run full `mvn test` suite and verify all unit/integration tests pass and `specs/008-dashboard-features-table/quickstart.md` scenarios are satisfied

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: Starts immediately (`T001`).
- **Foundational (Phase 2)**: Depends on Phase 1 (`T002`–`T005`) — blocks all user stories.
- **User Story 1 (Phase 3, P1)**: Depends on Phase 2.
- **User Story 2 (Phase 4, P2)**: Depends on Phase 2 and builds on US1 store/UI structures (`T006`–`T009`).
- **User Story 3 (Phase 5, P2)**: Depends on US2 (`T013`, `T015`).
- **Polish (Phase 6)**: Depends on Phases 3–5.

### Parallel Opportunities

- **Phase 2**: `T002` and `T003` can run in parallel before `T004` and `T005`.
- **Phase 3 (US1)**: `T006` (`InMemoryEventStore`) and `T007` (`PostgresEventStore`) can run in parallel; `T010` and `T011` test tasks can run in parallel.
- **Phase 6**: `T019` (`README.md`) can run in parallel with final code verification before `T020`.

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (`T001`) and Phase 2 (`T002`–`T005`).
2. Complete Phase 3 (`T006`–`T011`) for the core Feature Execution Summary table.
3. Validate US1 independently via `mvn test` and dashboard inspection.

### Incremental Delivery

1. Add Phase 4 (`T012`–`T016`) for independent 5-row pagination (`featurePage`).
2. Add Phase 5 (`T017`–`T018`) for synchronized global period switching and refresh.
3. Complete Phase 6 (`T019`–`T020`) for `README.md` alignment and full suite verification.
