# Research: Remove Top 5 Slowest Operations from Dashboard

**Feature**: `009-remove-slowest-operations`
**Date**: 2026-12-13

## Decisions & Findings

### 1. Dashboard Summary Projection Scope (`DashboardResponse` & Stores)

- **Decision**: Remove `slowestEvents` from `DashboardResponse` and stop computing/querying the top-5 slowest operations in both `InMemoryEventStore` and `PostgresEventStore`.
- **Rationale**: Keeping dead server-side SQL queries (`querySlowestEvents`) and stream sorting for `slowestEvents` when the UI no longer displays them wastes CPU/database I/O on every dashboard load and poll. Removing `slowestEvents` from `DashboardResponse` also keeps the API contract and documentation (`README.md`) truthful.
- **Alternatives considered**:
  - *UI-only removal (keep `slowestEvents` in `DashboardResponse`)*: Rejected because it leaves unused backend queries, dead model fields, and unnecessary payload bytes, and contradicts FR-004 ("The dashboard summary projection MUST omit the slowest-operations list").

### 2. Preservation of `durationMs` on `TelemetryEvent`

- **Decision**: Retain `durationMs` on `TelemetryEvent`, `EventIngestRequest`, database schema (`telemetry_events.duration_ms`), and raw event endpoints (`POST /api/v1/events`, `GET /api/v1/events`).
- **Rationale**: Only the aggregated "Top 5 Slowest Operations" dashboard ranking is being removed. Individual event ingestion, storage, and raw retrieval must continue preserving `durationMs` without breaking clients or tests (FR-005).
- **Alternatives considered**:
  - *Dropping `durationMs` from `TelemetryEvent` and DB schema*: Rejected because it would break event ingestion contracts and lose valuable per-event timing data.

### 3. Dashboard Upper Grid Layout (`styles.css` & `index.html`)

- **Decision**: Remove `<article class="card card-slowest">` from `src/main/resources/static/index.html`, remove slowest-operations DOM references and `renderSlowestOperations` from `src/main/resources/static/app.js`, and update `.top-grid` in `src/main/resources/static/styles.css` from `grid-template-columns: minmax(0, 2fr) minmax(0, 3fr)` to `minmax(0, 1fr)`.
- **Rationale**: `.top-grid` previously held two cards (`card-users` and `card-slowest`). Leaving the 2-column template after removing `card-slowest` would leave an empty 60%-width gap on desktop viewports. Switching `.top-grid` to single-column `minmax(0, 1fr)` lets `Top 5 Active Users` span cleanly without visual gaps on desktop or mobile (FR-002).
- **Alternatives considered**:
  - *Moving `Feature Execution Summary` into `.top-grid` next to `Top 5 Active Users`*: Rejected because `Feature Execution Summary` is a wide multi-column table designed for full-width `.bottom-grid`.

### 4. Documentation Synchronization (`README.md`)

- **Decision**: Update `README.md` to remove references to "Top 5 Slowest Operations" and `slowestEvents` in dashboard feature descriptions and sample `GET /api/v1/events?view=dashboard` responses.
- **Rationale**: Constitution Development Workflow & Quality Gates explicitly require a synchronized update to the root `README.md` whenever microservice functionalities or REST contracts change.
- **Alternatives considered**:
  - *Deferring `README.md` update*: Rejected as a Constitution gate violation.
