# Research: Dashboard UI Enhancements

**Feature**: `011-dashboard-ui-enhancements` | **Date**: 2026-12-13

## 1. Single-Row 20% / 80% Layout with Responsive Stacking

- **Decision**: Use CSS Grid on `.top-grid` with `grid-template-columns: minmax(0, 1fr) minmax(0, 4fr);` and `gap: 1.25rem` on desktop viewports (`> 1024px`), switching to `grid-template-columns: minmax(0, 1fr);` inside `@media (max-width: 1024px)`. Move the **Feature Execution Summary** `<article class="card card-features">` into `.top-grid` alongside `<article class="card card-users">`, leaving **Error Event Log** in `.bottom-grid`.
- **Rationale**: `1fr` and `4fr` represent an exact `1:4` (`20% / 80%`) ratio of the available grid track space after subtracting `gap: 1.25rem`. Using explicit percentages (`20% 80%`) combined with `gap: 1.25rem` would exceed `100%` total width and cause horizontal overflow. Wrapping each track in `minmax(0, ...)` prevents wide table content inside **Feature Execution Summary** or long user names inside **Top 5 Active Users** from expanding the grid tracks beyond their `20% / 80%` allocation.
- **Alternatives Considered**:
  - `flex: 0 0 20%` / `flex: 0 0 80%` with Flexbox: Requires `calc()` adjustments to account for `gap` and is less explicit about equal-height card stretching than CSS Grid.
  - `grid-template-columns: 20% 80%`: Causes horizontal overflow equal to the grid gap.

## 2. Minimal Section Header Icons

- **Decision**: Add lightweight inline SVG icons (`16x16`, `stroke="currentColor"`, `stroke-width="2"`, `fill="none"`, `aria-hidden="true"`) inside a flex wrapper alongside each `<h2 class="card-title">` for **Top 5 Active Users** (users icon), **Feature Execution Summary** (layers/workflow icon), and **Error Event Log** (alert-circle/triangle icon).
- **Rationale**: Inline SVGs require zero external network requests or icon font CDNs (preserving the zero-dependency offline-capable SPA), inherit theme colors automatically via `currentColor`, render crisply at any DPI, and remain invisible to screen readers via `aria-hidden="true"`.
- **Alternatives Considered**:
  - External icon library (e.g., Lucide/FontAwesome CDN): Rejected because it introduces external network dependencies and potential corporate proxy/offline failures.
  - Unicode emoji icons: Rejected because rendering varies across OS/browser and colors do not adapt cleanly to Light/Dark themes.

## 3. Dark Mode / Light Mode Toggle & Theme Tokens

- **Decision**: Define all surface, text, border, shadow, badge, table hover, topbar, modal backdrop, and code-block colors as CSS custom properties on `:root` (Light Mode default) and override them under `:root[data-theme="dark"]`. Replace all remaining hardcoded hex/rgba colors in `styles.css` (e.g., `.alert-banner`, `.badge-success`, `.badge-error`, `.data-table tbody tr:hover`, `.topbar`, `.error-pre`) with CSS variables. Add an accessible `<button id="theme-toggle-btn">` in `.controls` and a tiny inline `<script>` in `<head>` to apply the saved `telemetry-theme` from `localStorage` (inside `try/catch`) before first paint.
- **Rationale**: Applying `data-theme="dark"` on `<html>` via an inline `<head>` script eliminates flash of unstyled/light content (FOUC) on reload. Wrapping `localStorage` access in `try/catch` guarantees the dashboard and theme toggle still work in private/restricted browser modes where storage throws.
- **Alternatives Considered**:
  - Defaulting to `prefers-color-scheme`: Rejected because the spec requires Light Mode as the default when no saved preference exists, ensuring backward compatibility with the existing dashboard appearance.
  - Separate `dark.css` stylesheet toggled via JS: Rejected because it adds network latency and flash during theme switching, whereas CSS custom properties switch instantaneously (`< 100ms`).
