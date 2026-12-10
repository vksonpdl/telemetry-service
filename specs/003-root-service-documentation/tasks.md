# Tasks: Root Service Documentation

**Input**: Design documents from `/specs/003-root-service-documentation/`
**Prerequisites**: `plan.md` (required), `spec.md` (required), `research.md`, `data-model.md`, `contracts/root-documentation-structure.md`, `quickstart.md`

**Tests**: Not requested in the specification; verification is performed via `mvn test` and `quickstart.md` validation in the Polish phase.

**Organization**: Tasks are grouped by user story to enable independent implementation and verification of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., `US1`, `US2`, `US3`)
- Exact file paths are included in every description

## Phase 1: Setup (Codebase Fact-Gathering)

**Purpose**: Extract verified technical facts from the live codebase so all documented details match implementation (`FR-006`).

- [X] T001 Inspect `pom.xml`, `src/main/resources/application.yml`, and `docker-compose.yml` to verify exact versions, ports, environment variables, and dependency roles
- [X] T002 [P] Inspect `src/main/java/com/example/telemetry/controller/EventController.java`, `src/main/java/com/example/telemetry/exception/GlobalExceptionHandler.java`, and `src/main/java/com/example/telemetry/model/*.java` to verify all endpoint paths, DTO fields, validation rules, HTTP status codes, and standardized `errorCode`/`errorMessage` payloads
- [X] T003 [P] Inspect `src/main/java/com/example/telemetry/config/ObservabilityConfig.java` and `src/main/java/com/example/telemetry/service/TelemetryMetricsRecorder.java` to verify custom metric names, tags, and telemetry failure isolation behavior

---

## Phase 2: Foundational (Root Documentation Scaffold)

**Purpose**: Create the root documentation file structure before populating story-specific sections.

**⚠️ CRITICAL**: Must complete before User Story 1, 2, or 3 tasks edit `README.md`.

- [X] T004 Create the initial `README.md` scaffold at repository root `README.md` with title, table of contents, and section headings matching `specs/003-root-service-documentation/contracts/root-documentation-structure.md`

**Checkpoint**: `README.md` scaffold ready — user story sections can now be populated.

---

## Phase 3: User Story 1 - Onboard to Microservice Purpose and Functionalities (Priority: P1) 🎯 MVP

**Goal**: Enable any developer, operator, or stakeholder to understand the microservice's purpose and use all exposed REST functionalities directly from `README.md`.

**Independent Test**: A reader unfamiliar with the codebase can read only `README.md` and accurately describe the service's purpose, all 4 application endpoints, request/response JSON schemas, error codes, and `curl` usage commands without opening `src/`.

- [X] T005 [US1] Write the Service Overview section (purpose, scope, in-memory storage behavior, and repository layout) in `README.md`
- [X] T006 [US1] Write the Functionalities & REST API Reference section in `README.md` covering `POST /api/v1/events`, `GET /api/v1/events` (optional `eventType` filter), `GET /api/v1/events/{eventId}`, and `GET /api/v1/events/summary` with full JSON request/response examples, validation constraints, standardized `{errorCode, errorMessage}` error responses, and `curl` commands

**Checkpoint**: User Story 1 is complete and independently verifiable as the MVP root documentation.

---

## Phase 4: User Story 2 - Understand Technologies and Operational Setup (Priority: P2)

**Goal**: Provide a complete inventory of technologies, observability signals, configuration options, and runnable local setup/test instructions in `README.md`.

**Independent Test**: A developer can follow `README.md` alone to identify all stack technologies and start/verify the service locally using the documented environment variables, Docker Compose command, and Maven commands.

- [X] T007 [US2] Write the Technologies Used section in `README.md` documenting Java 17, Spring Boot 3.4.5, Apache Maven, Lombok, JUnit 5, Spring Boot Actuator, Micrometer Tracing (OpenTelemetry bridge), OpenTelemetry OTLP Exporter, Micrometer Prometheus Registry, and Docker Compose (`jaegertracing/all-in-one`)
- [X] T008 [US2] Write the Observability & Resilience section in `README.md` documenting Actuator endpoints (`/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`), Logstash structured JSON console logs (`traceId`, `spanId`), custom endpoint timers/counters, OTLP export, and non-blocking telemetry isolation
- [X] T009 [US2] Write the Getting Started, Configuration & Testing section in `README.md` documenting prerequisites, environment variables and defaults from `src/main/resources/application.yml`, optional Jaeger startup via `docker-compose.yml`, `mvn spring-boot:run`, and `mvn test`

**Checkpoint**: User Stories 1 and 2 are both complete and independently verifiable in `README.md`.

---

## Phase 5: User Story 3 - Keep Root Documentation Synchronized with Future Changes (Priority: P3)

**Goal**: Establish an explicit governance gate in `.specify/memory/constitution.md` and a maintenance policy in `README.md` so all future functional, technological, configuration, or operational changes keep `README.md` up to date.

**Independent Test**: Inspecting `.specify/memory/constitution.md` and `README.md` confirms that updating `README.md` is a mandatory quality gate for future changes and that explicit update triggers are clearly documented.

- [X] T010 [P] [US3] Write the Documentation Maintenance section in `README.md` listing explicit update triggers (endpoints/schemas, technologies/dependencies, configuration/ports/commands, observability) and referencing `.specify/memory/constitution.md`
- [X] T011 [P] [US3] Amend `.specify/memory/constitution.md` (`1.0.0` → `1.1.0`, `Last Amended: 2026-12-10`, updated `Sync Impact Report`) to add a mandatory root-documentation synchronization rule under `## Development Workflow & Quality Gates`

**Checkpoint**: All three user stories are complete and independently verifiable.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Final accuracy verification and runnable command validation across the completed deliverables.

- [X] T012 Cross-check `README.md` against `specs/003-root-service-documentation/contracts/root-documentation-structure.md` and `specs/003-root-service-documentation/spec.md` (`FR-001`–`FR-008`) to confirm 100% accuracy and zero unimplemented claims
- [X] T013 Run `mvn test` and execute all checks in `specs/003-root-service-documentation/quickstart.md` to verify documented commands and tests pass

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — start immediately (`T001`, `T002`, `T003` can run in parallel).
- **Phase 2 (Foundational)**: Depends on Phase 1 — `T004` creates `README.md` before story sections are written.
- **Phase 3 (US1, P1)**: Depends on `T004` (`T005` → `T006` sequentially on `README.md`).
- **Phase 4 (US2, P2)**: Depends on `T004` (sequentially edits `README.md` after US1 if done by a single author, or section-by-section).
- **Phase 5 (US3, P3)**: `T010` depends on `T004` (`README.md`); `T011` (`.specify/memory/constitution.md`) has no file conflict and can run in parallel with `T010` or earlier stories.
- **Phase 6 (Polish)**: Depends on all prior phases (`T012` → `T013`).

### Parallel Opportunities

- `T001`, `T002`, `T003` can all run in parallel during Setup.
- `T010` (`README.md`) and `T011` (`.specify/memory/constitution.md`) edit different files and can run in parallel.

### Parallel Example: Setup & US3

```text
# Setup fact-gathering in parallel:
T001: Inspect pom.xml, application.yml, docker-compose.yml
T002: Inspect EventController.java, GlobalExceptionHandler.java, model/*.java
T003: Inspect ObservabilityConfig.java, TelemetryMetricsRecorder.java

# US3 governance & maintenance note in parallel:
T010: Write Documentation Maintenance section in README.md
T011: Amend .specify/memory/constitution.md (v1.0.0 -> v1.1.0)
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (`T001`–`T003`) and Phase 2 (`T004`).
2. Complete Phase 3 (`T005`–`T006`) for User Story 1.
3. **STOP and VALIDATE**: Confirm `README.md` clearly explains service purpose and all REST endpoints with examples.

### Incremental Delivery

1. Setup + Foundational (`T001`–`T004`) → `README.md` scaffold ready.
2. User Story 1 (`T005`–`T006`) → Purpose & standalone API reference complete (MVP).
3. User Story 2 (`T007`–`T009`) → Technologies, observability, and local setup/test guide complete.
4. User Story 3 (`T010`–`T011`) → Ongoing synchronization rule enforced in `.specify/memory/constitution.md` and `README.md`.
5. Polish (`T012`–`T013`) → Full contract and `mvn test` verification complete.
