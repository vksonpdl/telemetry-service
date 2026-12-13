# Data Model: Documentation Structure & Maintenance Mapping

**Feature**: `010-split-readme-documentation`
**Date**: 2026-12-13

## Documentation Artifacts

### 1. Root Entry Point (`README.md`)

- **Role**: Concise high-level overview and navigation hub.
- **Required Sections**:
  - Title & one-line service summary
  - High-level Service Overview & Repository Layout (including `docs/`)
  - Technologies Used (summary table)
  - Documentation Index (links to all `docs/*.md` guides)
  - Quick Start (minimal run/test commands with link to `docs/setup-and-testing.md`)
  - Documentation Maintenance (synchronization rule + topic-to-document mapping table)

### 2. Topic Sub-Documents (`docs/*.md`)

| Document | Scope | Back-Link |
|---|---|---|
| `docs/dashboard.md` | Telemetry Observability Dashboard (`GET /`), global controls, widgets | `../README.md` |
| `docs/api-reference.md` | Standardized Error Contract, `POST /api/v1/events`, `GET /api/v1/events`, `GET /api/v1/events/{eventId}`, `GET /api/v1/events/summary` | `../README.md` |
| `docs/observability.md` | Actuator endpoints, OpenTelemetry/Micrometer tracing, structured JSON logging, custom metrics, resilient isolation | `../README.md` |
| `docs/setup-and-testing.md` | Prerequisites, environment variables, Docker/local run instructions, Maven test execution | `../README.md` |

### 3. Governance Gate (`.specify/memory/constitution.md`)

- **Rule**: `Development Workflow & Quality Gates` requires synchronized updates to `README.md` and affected `docs/*.md` files before any change affecting microservice functionalities, dashboard UI, REST contracts, technologies, configuration, observability signals, or operational setup is accepted.
