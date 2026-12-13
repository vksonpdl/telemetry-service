# Data Model: Dashboard UI Enhancements

**Feature**: `011-dashboard-ui-enhancements` | **Date**: 2026-12-13

## Client-Side Entities

### ThemePreference

Represents the user's selected visual appearance mode for the Spec Kit Telemetry Observability Dashboard.

- **Storage Location**: Browser `localStorage` under key `telemetry-theme`
- **Allowed Values**: `"light"` | `"dark"`
- **Default Value**: `"light"` (used when `telemetry-theme` is absent, invalid, or `localStorage` is inaccessible)
- **DOM Representation**: `data-theme` attribute on `document.documentElement` (`<html>`)
  - `"light"` (or attribute set to `"light"`) → Light Mode CSS tokens
  - `"dark"` (`data-theme="dark"`) → Dark Mode CSS tokens
- **State Transitions**:
  - Initial Load: Read `localStorage.getItem("telemetry-theme")` (with `try/catch`). If `"dark"`, apply `data-theme="dark"`; otherwise apply `data-theme="light"`.
  - User Toggle: Flip `"light"` ↔ `"dark"`, update `document.documentElement.dataset.theme`, update toggle button `aria-pressed` and label/icon, and persist to `localStorage.setItem("telemetry-theme", nextTheme)` (with `try/catch`).
