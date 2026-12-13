# Quickstart & Validation Guide: Dashboard UI Enhancements

**Feature**: `011-dashboard-ui-enhancements` | **Date**: 2026-12-13

## Prerequisites

- Java 17 and Maven installed
- Local PostgreSQL running (or run the Spring Boot application with the configured profile)

## 1. Automated Build & Test Verification

Run the existing Maven test suite to verify no regressions in static resource serving or backend services:

```powershell
mvn test
```

Expected: All tests pass.

## 2. Start the Service Locally

```powershell
mvn spring-boot:run
```

Open `http://localhost:8080/` in a browser.

## 3. End-to-End UI Validation Scenarios

1. **Combined Single-Row Layout (Desktop >= 1024px)**:
   - View the dashboard at desktop width (e.g., `1280px` or `1440px`).
   - Verify **Top 5 Active Users** and **Feature Execution Summary** appear side-by-side in the same row, with **Top 5 Active Users** at ~20% width and **Feature Execution Summary** at ~80% width, and zero horizontal page scrollbar.
   - Verify **Error Event Log** appears full-width below the combined row.
2. **Responsive Stacking (Narrow <= 1024px)**:
   - Resize the browser viewport to `768px` (or `375px` mobile).
   - Verify **Top 5 Active Users** and **Feature Execution Summary** stack vertically at full width.
3. **Section Header Icons**:
   - Verify **Top 5 Active Users**, **Feature Execution Summary**, and **Error Event Log** each display a crisp, minimal icon aligned beside the section title.
4. **Light Mode / Dark Mode Toggle & Persistence**:
   - Confirm the dashboard loads in Light Mode by default.
   - Click the theme toggle button in the top header bar.
   - Verify all cards, tables, badges, pagination controls, error banners, and the Error Event Details modal switch immediately to Dark Mode with legible contrast.
   - Reload the page (`F5`) and verify Dark Mode remains active.
   - Click the theme toggle button again and verify Light Mode is restored and persisted across reload.
5. **Regression Check**:
   - Change the `Time Period` dropdown, click `Reload`, paginate tables, and open an Error Event Details modal in both Light Mode and Dark Mode to confirm all existing interactions work normally.
