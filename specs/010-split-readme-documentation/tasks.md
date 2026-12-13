---

description: "Task list for splitting README.md into high-level overview and linked topic sub-documents"
---

# Tasks: Split README Documentation

**Input**: Design documents from `/specs/010-split-readme-documentation/`
**Prerequisites**: `plan.md` (required), `spec.md` (required), `research.md`, `data-model.md`, `contracts/documentation-structure.md`, `quickstart.md`

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Prepare target directory for split documentation files

- [X] T001 Create `docs/` directory at repository root (`docs/`)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: No blocking foundational infrastructure changes required — existing repository and `README.md` are ready.

**Checkpoint**: Foundation ready — user story implementation can begin immediately.

---

## Phase 3: User Story 1 - Concise Root README with Linked Topic Guides (Priority: P1) 🎯 MVP

**Goal**: Refactor `README.md` into a concise high-level entry point and move detailed topic documentation into four focused guides under `docs/` with bidirectional relative Markdown links.

**Independent Test**: Open `README.md`, confirm it is concise (>= 50% shorter than 363 lines) with working links to every `docs/*.md` guide, and confirm each `docs/*.md` guide retains 100% of its topic's details and links back to `../README.md`.

### Implementation for User Story 1

- [X] T002 [P] [US1] Create `docs/dashboard.md` containing the full Telemetry Observability Dashboard (`GET /`) documentation and a back-link to `../README.md`
- [X] T003 [P] [US1] Create `docs/api-reference.md` containing the Standardized Error Contract and all four REST API endpoints (`POST /api/v1/events`, `GET /api/v1/events`, `GET /api/v1/events/{eventId}`, `GET /api/v1/events/summary`) with a back-link to `../README.md`
- [X] T004 [P] [US1] Create `docs/observability.md` containing Actuator endpoints, OpenTelemetry/Micrometer tracing, structured JSON logging, custom Micrometer metrics, and resilient telemetry isolation with a back-link to `../README.md`
- [X] T005 [P] [US1] Create `docs/setup-and-testing.md` containing prerequisites, environment variables table, local Docker/service run instructions, and automated test commands with a back-link to `../README.md`
- [X] T006 [US1] Refactor `README.md` into a concise high-level entry point (Service Overview, Repository Layout including `docs/`, Technologies Used summary, Documentation Index linking to `docs/*.md`, Quick Start, and Documentation Maintenance summary)

**Checkpoint**: User Story 1 is complete and independently verifiable via `README.md` and `docs/*.md`.

---

## Phase 4: User Story 2 - Synchronized Documentation Governance for Future Changes (Priority: P2)

**Goal**: Ensure future functional, contract, configuration, observability, or operational changes require synchronized updates to both `README.md` and affected `docs/*.md` files.

**Independent Test**: Review `.specify/memory/constitution.md` and `README.md` (`Documentation Maintenance`); verify both explicitly mandate synchronized updates across `README.md` and `docs/*.md` and provide a clear topic-to-document mapping.

### Implementation for User Story 2

- [X] T007 [P] [US2] Update `.specify/memory/constitution.md` (`2.0.0` → `2.0.1` with Sync Impact Report) so `Development Workflow & Quality Gates` requires synchronized updates to both root `README.md` and affected `docs/*.md` files
- [X] T008 [US2] Add the topic-to-document maintenance mapping table (mapping overview, dashboard UI, REST APIs, observability, and setup/config/testing to `README.md` and `docs/*.md`) in `README.md`

**Checkpoint**: User Stories 1 and 2 are complete and aligned with project governance.

---

## Phase 5: Polish & Cross-Cutting Concerns

**Purpose**: Validate link integrity, content retention, and build health

- [X] T009 Verify `README.md` line count reduction (>= 50%), 100% content retention across `README.md` and `docs/*.md`, and all relative links per `specs/010-split-readme-documentation/quickstart.md`
- [X] T010 Run `mvn test` in `pom.xml` to confirm no regressions in build or tests

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — start immediately.
- **Foundational (Phase 2)**: None required.
- **User Story 1 (Phase 3)**: Depends on `T001`; `T002`–`T005` can run in parallel, followed by `T006` (`README.md` refactor).
- **User Story 2 (Phase 4)**: `T007` can run in parallel with Phase 3; `T008` updates `README.md` after `T006`.
- **Polish (Phase 5)**: Depends on all tasks in Phases 3 and 4 completing.

### Parallel Example: User Story 1

```text
T002 [P] [US1] Create docs/dashboard.md
T003 [P] [US1] Create docs/api-reference.md
T004 [P] [US1] Create docs/observability.md
T005 [P] [US1] Create docs/setup-and-testing.md
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete `T001` (`docs/` directory).
2. Create `T002`–`T005` in parallel, then refactor `README.md` (`T006`).
3. **STOP and VALIDATE**: Check `README.md` length and verify all links to/from `docs/*.md`.

### Incremental Delivery

1. Deliver MVP (User Story 1: split `README.md` + `docs/*.md`).
2. Deliver User Story 2 (`T007`–`T008`: Constitution gate + maintenance mapping table).
3. Run Phase 5 (`T009`–`T010`) for full validation.
