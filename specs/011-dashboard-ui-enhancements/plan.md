# Implementation Plan: Dashboard UI Enhancements

**Branch**: `011-dashboard-ui-enhancements` | **Date**: 2026-12-13 | **Spec**: [spec.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/011-dashboard-ui-enhancements/spec.md)

**Input**: Feature specification from `/specs/011-dashboard-ui-enhancements/spec.md`

## Summary

Enhance the Spec Kit Telemetry Observability Dashboard (`src/main/resources/static/`) with three UI improvements:
1. Combine **Top 5 Active Users** (20% width) and **Feature Execution Summary** (80% width) into a single horizontal row on desktop viewports (`> 1024px`), stacking vertically on narrower viewports, while keeping **Error Event Log** full-width below.
2. Add minimal, theme-adaptive inline SVG icons (`aria-hidden="true"`, `stroke="currentColor"`) to each of the three section headers (**Top 5 Active Users**, **Feature Execution Summary**, and **Error Event Log**).
3. Add a **Light Mode / Dark Mode** toggle button in the top navigation bar backed by CSS custom properties (`:root` / `:root[data-theme="dark"]`) and resilient `localStorage` persistence (`telemetry-theme`), defaulting to Light Mode.

## Technical Context

**Language/Version**: HTML5, CSS3, Vanilla ES6+ JavaScript (served by Java 17 / Spring Boot 3.x)  
**Primary Dependencies**: None (zero-dependency static SPA served from `src/main/resources/static/`)  
**Storage**: Browser `localStorage` (client-side `telemetry-theme` preference; no backend database changes)  
**Testing**: JUnit 5 / Maven (`mvn test`) for backend & static resource serving; browser/DOM verification per `quickstart.md`  
**Target Platform**: Modern desktop and mobile web browsers (responsive breakpoint at `1024px`)  
**Project Type**: Spring Boot web service with embedded static Single Page Application  
**Performance Goals**: Theme switch completes in `< 100ms` with no page reload and zero flash of wrong theme on initial load  
**Constraints**: Zero external icon CDNs or JS frameworks; graceful fallback if `localStorage` is blocked; no horizontal page overflow at `>= 1024px`  
**Scale/Scope**: 3 static frontend files (`index.html`, `styles.css`, `app.js`) plus synchronized documentation (`docs/dashboard.md`, `README.md` if applicable)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Standardized Technology Stack**: Pass — Java 17, Spring Boot 3.x, Maven, Lombok, JUnit 5 remain unchanged; static assets continue to be served from `src/main/resources/static/` with zero external dependencies.
- **II. Uniform JSON REST & Error Contracts**: Pass — No REST API endpoints or JSON payloads are added or modified.
- **III. Observability & Telemetry (NON-NEGOTIABLE)**: Pass — Existing backend Actuator, Micrometer Tracing, Prometheus metrics, and structured logging are unaffected.
- **IV. Resilient Telemetry Isolation**: Pass — Client-side UI layout, icons, and `localStorage` theme preference (wrapped in `try/catch`) cannot degrade or block telemetry ingestion/query APIs.
- **Development Workflow & Quality Gates**: Pass (with action item) — `docs/dashboard.md` (and `README.md` if high-level dashboard layout summary changes) MUST be updated in sync with the dashboard UI changes, and `mvn test` MUST pass before completion.

*Post-Phase 1 Re-check*: All design artifacts (`research.md`, `data-model.md`, `contracts/dashboard-ui-contract.md`, `quickstart.md`) preserve full compliance with all Constitution principles.

## Project Structure

### Documentation (this feature)

```text
specs/011-dashboard-ui-enhancements/
├── plan.md              # This file (/speckit-plan command output)
├── research.md          # Phase 0 output (/speckit-plan command)
├── data-model.md        # Phase 1 output (/speckit-plan command)
├── quickstart.md        # Phase 1 output (/speckit-plan command)
├── contracts/           # Phase 1 output (/speckit-plan command)
│   └── dashboard-ui-contract.md
└── tasks.md             # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/
├── main/
│   └── resources/
│       └── static/
│           ├── index.html   # Combined row markup, section header icons, theme toggle button, early theme init
│           ├── styles.css   # 1fr:4fr (20%/80%) grid layout, header icon alignment, dark theme CSS variables
│           └── app.js       # Theme toggle state management, aria-pressed/label updates, safe localStorage
└── test/
    └── java/                # Existing JUnit 5 test suite (must continue to pass)

docs/
└── dashboard.md             # Synchronized documentation for updated layout, icons, and theme toggle
```

**Structure Decision**: Modify the existing zero-dependency static SPA under `src/main/resources/static/` (`index.html`, `styles.css`, `app.js`) and update `docs/dashboard.md` to reflect the new dashboard layout and theme toggle. No new backend Java classes or REST endpoints are needed.

## Complexity Tracking

> No Constitution Check violations; table not applicable.
