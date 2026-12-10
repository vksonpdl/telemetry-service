# Phase 0 Research: Root Service Documentation

**Feature**: `003-root-service-documentation` | **Date**: 2026-12-10

## 1. Root Documentation Format & Placement

- **Decision**: Place the primary service documentation at `README.md` in the repository root.
- **Rationale**: `README.md` is the universal entry point rendered by Git hosting platforms, IDEs, and developer tooling, satisfying `FR-001` and `SC-001` without requiring navigation into subdirectories.
- **Alternatives considered**: Placing documentation inside `docs/README.md` (rejected because `FR-001` requires a root-level entry point and `docs/chat/` is currently used for chat artifacts).

## 2. Standalone Reference Scope & Source-of-Truth Verification

- **Decision**: Author `README.md` as a comprehensive standalone reference (`FR-003` clarification) whose technical facts (endpoints, DTO fields, validation rules, error codes, configuration properties, ports, and Maven/Docker commands) are extracted directly from the live codebase (`pom.xml`, `application.yml`, `docker-compose.yml`, `EventController.java`, `GlobalExceptionHandler.java`, and model/service classes) rather than copied from older feature specs alone.
- **Rationale**: Feature specs describe intent at creation time, whereas the live codebase reflects what is actually implemented (`FR-006`). Cross-checking both ensures 100% accuracy (`SC-002`).
- **Alternatives considered**: Summarizing only from `specs/001-*` and `specs/002-*` (rejected because `FR-006` forbids documenting unimplemented or drifted behavior).

## 3. Future-Change Synchronization Mechanism

- **Decision**: Enforce ongoing documentation synchronization by amending `.specify/memory/constitution.md` (`1.0.0` → `1.1.0`, `MINOR` bump) to add an explicit gate under **Development Workflow & Quality Gates**, paired with a **Documentation Maintenance** section inside `README.md` (`FR-007`, `FR-008`).
- **Rationale**: The Constitution explicitly governs all future feature specs, implementation plans, task lists, and pull requests ("All feature specifications, implementation plans, task lists, and pull requests MUST be verified for compliance with these principles before acceptance"). Amending it creates a single authoritative gate without modifying core Spec Kit templates.
- **Alternatives considered**:
  - Advisory note in `README.md` only (rejected in `/speckit-clarify` Q1).
  - Modifying `.specify/templates/plan-template.md` and `tasks-template.md` (rejected to avoid customizing core Spec Kit templates).

## 4. Constitution Amendment Versioning

- **Decision**: Increment `.specify/memory/constitution.md` from `1.0.0` to `1.1.0` (`MINOR`) and update its `Sync Impact Report` comment and `Last Amended` date (`2026-12-10`).
- **Rationale**: Per the Constitution's Versioning Policy, adding a material expansion of existing mandatory rules under Development Workflow & Quality Gates is a `MINOR` change.
- **Alternatives considered**: `PATCH` bump (rejected because adding a mandatory quality gate expands enforceable rules rather than merely clarifying wording).
