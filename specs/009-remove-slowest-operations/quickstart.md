# Quickstart Validation Guide: Remove Top 5 Slowest Operations

**Feature**: `009-remove-slowest-operations`

## Prerequisites

- Java 17 and Maven (`mvn`) installed
- Optional: Docker / Testcontainers for PostgreSQL integration tests

## 1. Run Automated Test Suite

Run all unit and integration tests via Maven:

```powershell
mvn test
```

**Expected outcome**:
- All JUnit 5 tests pass (`EventControllerTest`, `EventControllerIntegrationTest`, `InMemoryEventStoreTest`, `PostgresEventStoreIntegrationTest` if Docker is available).
- Dashboard summary tests assert `topUsers`, `errors`, and `features` without `slowestEvents`.
- Raw event ingestion and retrieval tests confirm `durationMs` is still persisted and returned.

## 2. Verify Dashboard UI & API Locally

Start the application:

```powershell
mvn spring-boot:run
```

1. Open `http://localhost:8080/` in a browser:
   - Confirm **Top 5 Active Users**, **Feature Execution Summary**, and **Error Event Log** are rendered.
   - Confirm **Top 5 Slowest Operations** is not present anywhere on the page.
   - Switch time periods (`1h`, `1d`, `7d`, `30d`, `All Time`) and verify all remaining widgets refresh without console or network errors.
   - Resize the browser between desktop (`>1024px`) and mobile (`<=768px`) widths and confirm `Top 5 Active Users` spans cleanly with no empty column gap.
2. Query the dashboard summary API directly:

```powershell
curl.exe -s "http://localhost:8080/api/v1/events?view=dashboard&period=1d"
```

**Expected outcome**:
- JSON response includes `period`, `since`, `generatedAt`, `topUsers`, `errors`, and `features`, and does **not** contain `slowestEvents`.
