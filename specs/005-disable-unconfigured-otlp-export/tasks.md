# Tasks: Remove OTLP Span Export

**Input**: Design documents from `specs/005-disable-unconfigured-otlp-export/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/`, and `quickstart.md`

**Tests**: Focused JUnit 5 regression and integration tests are included to verify exporter absence, ignored legacy enablement settings, log correlation, and unchanged event/Prometheus behavior.

**Organization**: Tasks are grouped by the single P1 user story. No domain model or REST API implementation changes are required.

## Phase 1: Setup (Governance Prerequisite)

**Purpose**: Clear the constitution conflict before any implementation begins.

- [X] T001 Propose and obtain maintainer approval for an amendment to `.specify/memory/constitution.md` removing the mandatory OTLP-exporter requirement while retaining trace/span log correlation and Prometheus requirements; update the constitution only after approval

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: No additional shared code foundation is needed; T001 is the blocking governance prerequisite for all story work.

---

## Phase 3: User Story 1 - No OTLP Export with Metrics Uninterrupted (Priority: P1) 🎯 MVP

**Goal**: Permanently remove application-managed OTLP span export while preserving trace/span log correlation, event ingestion, summaries, and Prometheus metrics.

**Independent Test**: With no collector, start the service, submit at least 10 valid events, configure the legacy OTLP enablement variables, then verify no spans are sent, no exporter timeout errors appear for five minutes, and event/summary/Prometheus behavior remains intact.

### Tests for User Story 1

- [X] T002 [P] [US1] Add or update integration coverage proving no OTLP span exporter is active and legacy enablement variables cannot send spans in `src/test/java/com/example/telemetry/controller/OtlpResilienceIntegrationTest.java`
- [X] T003 [P] [US1] Verify trace/span log correlation and unchanged event ingestion, summary, and Prometheus counter behavior in `src/test/java/com/example/telemetry/controller/EventControllerIntegrationTest.java`

### Implementation for User Story 1

- [X] T004 [P] [US1] Remove the OTLP span-export dependency and exporter bean/configuration from `pom.xml`, `src/main/java/com/example/telemetry/config/ObservabilityConfig.java`, and `src/main/resources/application.yml`, while retaining the tracing bridge and Prometheus registry
- [X] T005 [P] [US1] Remove the optional Jaeger collector service and OTLP listener port mappings from `docker-compose.yml`
- [X] T006 [P] [US1] Update `README.md` to remove OTLP span-export enablement and Jaeger instructions, state that span export is unsupported, and document preserved log correlation and Prometheus metrics

**Checkpoint**: With T001 approved and T002-T006 complete, the service must not export spans under any supported profile or legacy enablement setting, while the independent acceptance test remains green.

---

## Phase 4: Polish & Cross-Cutting Validation

**Purpose**: Validate the complete story and keep the design/run guide aligned.

- [X] T007 Run `mvn test` and the no-collector event, log, summary, and Prometheus scenarios in `specs/005-disable-unconfigured-otlp-export/quickstart.md`; resolve failures before acceptance

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: T001 requires a governance proposal and maintainer approval; it blocks all implementation work.
- **Foundational (Phase 2)**: No additional code tasks; the Phase 1 governance gate is the shared prerequisite.
- **User Story 1 (Phase 3)**: Depends on T001. Write/adjust tests T002 and T003 first; implementation and documentation tasks follow.
- **Polish (Phase 4)**: T007 depends on T001-T006.

### Task Dependency Graph

```text
T001 -> (T002, T003) -> (T004, T005, T006) -> T007
```

### User Story Dependencies

- **User Story 1 (P1)**: Starts only after the approved constitution amendment. It is the only user story and has no dependency on another story.

### Within User Story 1

- T002 and T003 can run in parallel because they update separate test files.
- Complete T002 and T003 before exporter removal so the tests capture the required behavior.
- T004, T005, and T006 can run in parallel after the tests are in place because they change separate dependency/configuration, Compose, and README files.
- T007 runs after all story tasks.

## Parallel Opportunities

### User Story 1

```text
After T001 is approved:
T002 — exporter absence and legacy setting tests
T003 — log correlation and event/metrics continuity tests

After both tests are ready:
T004 — Maven dependency and application configuration
T005 — Docker Compose collector removal
T006 — README operational guidance
```

## Implementation Strategy

### MVP First

1. Complete T001 and obtain the required constitution approval.
2. Add the independent regression checks in T002 and T003.
3. Remove exporter wiring and deployment/documentation support in T004-T006.
4. Run T007 and verify the P1 scenario independently.

The P1 story is the entire feature; there are no lower-priority stories to defer.

### Incremental Delivery

1. Do not begin implementation until the constitution amendment is approved.
2. Establish the no-export and behavior-preservation tests.
3. Remove OTLP span exporting and its collector setup.
4. Validate the API, logs, metrics, and documentation together before acceptance.

## Notes

- `[P]` marks tasks that can proceed in parallel after their stated prerequisites.
- `[US1]` maps tasks to the sole user story in `spec.md`.
- No tasks are needed for `data-model.md` because the feature introduces no entities or schema changes.
- The task list does not authorize implementation before T001 is complete.
