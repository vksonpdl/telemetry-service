---

description: "Task list for Dashboard UI Enhancements"
---

# Tasks: Dashboard UI Enhancements

**Input**: Design documents from `/specs/011-dashboard-ui-enhancements/`
**Prerequisites**: plan.md (required), spec.md (required for user stories), research.md, data-model.md, contracts/, quickstart.md

**Tests**: Not explicitly requested in the feature specification; existing Maven JUnit 5 suite (`mvn test`) and `quickstart.md` validation scenarios are used to verify zero regressions.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

## Path Conventions

- Static dashboard UI assets: `src/main/resources/static/` (`index.html`, `styles.css`, `app.js`)
- Synchronized documentation: `docs/dashboard.md`

---

## Phase 1: Setup (Baseline Verification)

**Purpose**: Verify the existing project builds and passes tests cleanly before making UI changes.

- [X] T001 Run `mvn test` to confirm baseline build and test suite pass in `pom.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: No shared backend or database prerequisites are required for these static UI enhancements; user story phases can proceed directly in priority order.

---

## Phase 3: User Story 1 - Combined Single-Row Layout for Users and Features (Priority: P1) 🎯 MVP

**Goal**: Arrange **Top 5 Active Users** (20% width) and **Feature Execution Summary** (80% width) side-by-side in a single row on desktop viewports (`> 1024px`), stacking vertically on narrow viewports (`<= 1024px`), with **Error Event Log** full-width below.

**Independent Test**: Open `http://localhost:8080/` on a desktop viewport (`>= 1280px`) and verify **Top 5 Active Users** and **Feature Execution Summary** render in the same horizontal row at a 20% / 80% width ratio with zero horizontal page overflow, and stack vertically at `<= 1024px`.

### Implementation for User Story 1

- [X] T002 [US1] Move `<article class="card card-features">` into `<section class="top-grid">` alongside `<article class="card card-users">` and keep `<article class="card card-errors">` in `<section class="bottom-grid">` in `src/main/resources/static/index.html`
- [X] T003 [US1] Update `.top-grid` to `grid-template-columns: minmax(0, 1fr) minmax(0, 4fr);` for desktop and `minmax(0, 1fr)` under `@media (max-width: 1024px)` in `src/main/resources/static/styles.css`
- [X] T004 [US1] Ensure long user labels in `.card-users` truncate cleanly without overflowing the 20% track and `.card-features .table-scroll` scrolls horizontally within its 80% track in `src/main/resources/static/styles.css`

**Checkpoint**: User Story 1 is independently functional and testable as the MVP layout enhancement.

---

## Phase 4: User Story 2 - Dark Mode and Light Mode Theme Toggle (Priority: P2)

**Goal**: Provide an accessible Light Mode / Dark Mode toggle in the top navigation bar that switches all dashboard surfaces, tables, badges, banners, and modals immediately (`< 100ms`) and persists `ThemePreference` (`"light"` | `"dark"`, default `"light"`) in browser `localStorage` under `telemetry-theme`.

**Independent Test**: Load the dashboard (confirming Light Mode default), click `#theme-toggle-btn` to switch to Dark Mode, verify readability across all panels and the Error Event Details modal, reload the page to confirm persistence, and toggle back to Light Mode.

### Implementation for User Story 2

- [X] T005 [US2] Add early `localStorage` (`telemetry-theme`) initialization `<script>` in `<head>` (defaulting to `"light"`, wrapped in `try/catch`) and add `<button id="theme-toggle-btn" class="btn-secondary btn-sm theme-toggle" type="button" aria-pressed="false">` inside `.controls` in `src/main/resources/static/index.html`
- [X] T006 [US2] Replace all hardcoded hex/rgba colors in `src/main/resources/static/styles.css` with CSS custom properties and define `:root[data-theme="dark"]` token overrides covering topbar, cards, tables, hover states, badges, error banner, pagination, modal, and `.error-pre`
- [X] T007 [US2] Implement theme toggle handler in `src/main/resources/static/app.js` to toggle `document.documentElement.dataset.theme` (`"light"` ↔ `"dark"`), update `aria-pressed`, `aria-label`, and button icon/text, and persist `telemetry-theme` in `localStorage` with `try/catch` fallback

**Checkpoint**: User Stories 1 and 2 both work independently and together without regressions.

---

## Phase 5: User Story 3 - Minimal Icons in Section Headers (Priority: P3)

**Goal**: Display a minimal, theme-adaptive inline SVG icon (`16x16`, `stroke="currentColor"`, `aria-hidden="true"`) beside each of the three section headers (**Top 5 Active Users**, **Feature Execution Summary**, and **Error Event Log**).

**Independent Test**: Inspect all three section headers in both Light Mode and Dark Mode and verify each displays a distinct minimal icon aligned with its heading text and adapting color cleanly to the active theme.

### Implementation for User Story 3

- [X] T008 [US3] Wrap each `<h2 class="card-title">` in `.card-title-row` and add minimal `16x16` inline `<svg class="section-icon" aria-hidden="true">` icons for **Top 5 Active Users**, **Feature Execution Summary**, and **Error Event Log** in `src/main/resources/static/index.html`
- [X] T009 [US3] Add `.card-title-row` flex alignment and `.section-icon` sizing/color styles (`color: var(--text-muted)`) in `src/main/resources/static/styles.css`

**Checkpoint**: All three user stories are complete and independently verifiable.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Synchronize project documentation per Constitution gates and run final verification.

- [X] T010 [P] Update `docs/dashboard.md` to document the combined 20% / 80% row layout, section header icons, and Light/Dark mode toggle
- [X] T011 Run `mvn test` and verify all end-to-end scenarios in `specs/011-dashboard-ui-enhancements/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — starts immediately.
- **User Story 1 (Phase 3)**: Starts after Phase 1.
- **User Story 2 (Phase 4)**: Independent functionally of US1, but modifies `index.html` and `styles.css`; execute sequentially after US1 to avoid merge/edit conflicts in the same files.
- **User Story 3 (Phase 5)**: Independent functionally of US1/US2, but modifies `index.html` and `styles.css`; execute after US2.
- **Polish (Phase 6)**: `T010` (`docs/dashboard.md`) can run in parallel once UI behavior is finalized; `T011` runs after all edits are complete.

### Parallel Opportunities

- `T006` (`styles.css`) and `T007` (`app.js`) in User Story 2 touch different files and can be implemented in parallel after `T005` (`index.html`).
- `T010` (`docs/dashboard.md`) can run in parallel with `T008`–`T009` once requirements are locked.

---

## Parallel Example: User Story 2

```text
# After T005 (index.html theme toggle & head init script):
Task: "T006 [US2] Define CSS custom properties and :root[data-theme='dark'] in src/main/resources/static/styles.css"
Task: "T007 [US2] Implement theme toggle handler and safe localStorage persistence in src/main/resources/static/app.js"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (`T001`).
2. Complete Phase 3 (`T002`–`T004`).
3. **STOP and VALIDATE**: Verify 20% / 80% desktop layout and mobile stacking.

### Incremental Delivery

1. Deliver US1 (combined 20% / 80% single-row layout).
2. Deliver US2 (Light / Dark mode toggle with `localStorage` persistence).
3. Deliver US3 (minimal section header icons).
4. Complete Polish (`T010`–`T011`: synchronized `docs/dashboard.md` + `mvn test` + `quickstart.md` validation).
