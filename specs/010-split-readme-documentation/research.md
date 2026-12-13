# Research: Split README Documentation

**Feature**: `010-split-readme-documentation`
**Date**: 2026-12-13

## Decisions & Findings

### 1. Documentation Directory & File Split Structure

- **Decision**: Place topic sub-documents in `docs/` at the repository root:
  - `docs/dashboard.md` — Telemetry Observability Dashboard (`GET /`)
  - `docs/api-reference.md` — Functionalities, Standardized Error Contract & REST API Reference
  - `docs/observability.md` — Observability & Resilience (Actuator, Tracing, Logging, Metrics, Isolation)
  - `docs/setup-and-testing.md` — Prerequisites, Environment Variables, Run Locally & Automated Tests
- **Rationale**: `README.md` currently spans 363 lines across four distinct deep-dive areas plus high-level overview/stack/maintenance sections. Splitting into 4 focused files under `docs/` keeps `README.md` concise (~100–130 lines, >50% reduction) while giving each topic a single canonical home.
- **Alternatives considered**:
  - *Keeping everything in `README.md` with collapsible `<details>` blocks*: Rejected because the file remains long and monolithic, and does not satisfy the user's request for separate sub-markdown files.
  - *Splitting into 8+ micro-files (one per endpoint)*: Rejected because it fragments closely related API contracts (e.g., error contract + 4 endpoints) and increases navigation overhead.

### 2. Bidirectional Navigation & Relative Links

- **Decision**: `README.md` links to each guide via `docs/<file>.md`, and every `docs/<file>.md` includes a top/bottom navigation link back to `../README.md` (and cross-links to sibling `docs/*.md` files where relevant).
- **Rationale**: Standard relative Markdown links work consistently on GitHub, local editors, and IDE previews without external tooling.
- **Alternatives considered**:
  - *Root-relative links (`/docs/...`)*: Rejected because some Markdown viewers and local previews resolve relative paths (`../README.md`, `docs/...`) more reliably.

### 3. Synchronized Future Updates (Governance & Maintenance Mapping)

- **Decision**:
  1. Amend `.specify/memory/constitution.md` (`2.0.0` → `2.0.1`, PATCH refinement) in `Development Workflow & Quality Gates` so the documentation gate explicitly requires synchronized updates to **both** root `README.md` and any affected `docs/*.md` files.
  2. Include a **Documentation Maintenance** topic-to-file mapping table in `README.md` (mapping dashboard UI, REST APIs, observability, configuration/setup, and technologies to `README.md` and the exact `docs/*.md` file).
- **Rationale**: Spec Kit workflows (`/speckit-plan`, `/speckit-implement`, and code reviews) read `.specify/memory/constitution.md` and `README.md`. Updating both guarantees future features keep `README.md` and `docs/*.md` synchronized.
- **Alternatives considered**:
  - *Only adding a note in `README.md` without updating the Constitution*: Rejected because Spec Kit's Constitution Check gate reads `.specify/memory/constitution.md` directly.
