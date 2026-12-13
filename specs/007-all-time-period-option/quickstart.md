# Quickstart Validation Guide: All-Time Period Option

**Feature**: `007-all-time-period-option` | **Date**: 2026-12-13

## Prerequisites

- Java 17 and Apache Maven (`mvn`) installed
- PostgreSQL running (or Docker available for Testcontainers integration tests)

## 1. Automated Test Verification

Run the full Maven test suite to verify unit, controller, and PostgreSQL integration tests (including `period=all`, `period=all` + `since` conflict rejection, and events older than 30 days):

```powershell
mvn test
```

Expected outcome: All JUnit 5 tests pass with zero failures or skipped assertions.

## 2. End-to-End Local Verification

1. Start the application:

   ```powershell
   mvn spring-boot:run
   ```

2. Open the Spec Kit Telemetry Observability dashboard in a browser at `http://localhost:8080/`.
3. Verify the **Time Period** dropdown defaults to `1 Day` and includes `All Time` alongside `1 Hour`, `1 Day`, `10 Days`, and `30 Days`.
4. Select **All Time** and confirm:
   - The dashboard issues `GET /api/v1/events?view=dashboard&period=all&page=0`.
   - Top 5 Active Contributors, Top 5 Slowest Operations, and Error Event Log reflect all stored records (including any historical records older than 30 days).
   - Clicking **Reload** or navigating error pages preserves the `All Time` selection.
   - Switching back to `1 Day` resets pagination to Page 1 and re-applies the 1-day lookback window.
5. Verify API contract validation directly:
   - `GET http://localhost:8080/api/v1/events?view=dashboard&period=all` returns HTTP `200` with `"period": "all"` and `"since": null`.
   - `GET http://localhost:8080/api/v1/events?period=all` returns HTTP `200` with all stored events.
   - `GET http://localhost:8080/api/v1/events?period=all&since=2026-01-01T00:00:00Z` returns HTTP `400` with JSON `errorCode` and `errorMessage`.
