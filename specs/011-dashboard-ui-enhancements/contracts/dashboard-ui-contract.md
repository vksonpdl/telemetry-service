# Dashboard UI Contract: Layout, Header Icons, and Theme Toggle

**Feature**: `011-dashboard-ui-enhancements` | **Date**: 2026-12-13

## 1. Layout Grid Contract

- **Combined Top Row (`.top-grid`)**:
  - Contains `<article class="card card-users">` (**Top 5 Active Users**) and `<article class="card card-features">` (**Feature Execution Summary**).
  - **Desktop (`> 1024px`)**: Two-column CSS Grid (`minmax(0, 1fr) minmax(0, 4fr)`) yielding a `20%` / `80%` width split of available track space with `1.25rem` gap and zero horizontal page overflow.
  - **Mobile/Tablet (`<= 1024px`)**: Single-column CSS Grid (`minmax(0, 1fr)`) stacking **Top 5 Active Users** above **Feature Execution Summary**.
- **Bottom Row (`.bottom-grid`)**:
  - Contains `<article class="card card-errors">` (**Error Event Log**) at full container width (`minmax(0, 1fr)`).

## 2. Section Header Icon Contract

Each section header (`Top 5 Active Users`, `Feature Execution Summary`, `Error Event Log`) renders a minimal inline `<svg>` icon (`width="16"`, `height="16"`, `stroke="currentColor"`, `aria-hidden="true"`) paired inline with `<h2 class="card-title">`:
- **Top 5 Active Users**: Users/contributors outline icon
- **Feature Execution Summary**: Layers/workflow outline icon
- **Error Event Log**: Alert/error outline icon

## 3. Theme Toggle Control Contract

- **Location**: Inside `.topbar-inner > .controls` in `index.html`.
- **Element**: `<button id="theme-toggle-btn" class="btn-secondary btn-sm theme-toggle" type="button" aria-pressed="false" aria-label="Switch to dark mode">`
- **Behavior**:
  - Clicking toggles `document.documentElement.dataset.theme` between `"light"` and `"dark"`.
  - Updates `aria-pressed` (`"true"` in dark mode, `"false"` in light mode), `aria-label`, and visible icon/text (`Dark` when in light mode or current mode indicator—specifically clear sun/moon icon + label).
  - Persists selection to `localStorage` key `"telemetry-theme"` (non-blocking if storage is unavailable).
