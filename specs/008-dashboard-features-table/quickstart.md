# Quickstart Validation Guide: Feature Execution Summary Table

**Feature**: `008-dashboard-features-table`

## Prerequisites
- Java 17 and Apache Maven installed
- Docker running (for Testcontainers PostgreSQL integration tests) or local PostgreSQL configured

## 1. Run Automated Test Suite
Execute all unit and integration tests:
```powershell
mvn test
```
Expected: All existing tests plus new unit/integration tests for `FeatureExecutionSummary` grouping, status derivation, sorting, `featurePage` pagination, and `"Unspecified"` fallback pass.

## 2. Start the Service Locally
```powershell
mvn spring-boot:run
```

## 3. Ingest Sample Feature Telemetry Events
Send sample events via `POST /api/v1/events` covering:
- A completed feature (`metadata.feature = "008-dashboard-features-table"`) with multiple users/agents and latest event `eventType = "SPECKIT_IMPLEMENT"`, `severity = "INFO"`.
- An in-progress feature (`metadata.feature = "007-all-time-period-option"`) where the latest event is not `SPECKIT_IMPLEMENT` + `INFO`.
- An event without `metadata.feature` (to verify `"Unspecified"` grouping).
- At least 6 distinct features to verify 5-per-page pagination.

## 4. Verify API & Dashboard UI
1. Query `GET /api/v1/events?view=dashboard&period=1d&featurePage=0` and verify `features.content` has 5 items sorted by `lastExecution` descending, with `features.totalPages >= 2`.
2. Query `GET /api/v1/events?view=dashboard&period=1d&featurePage=1` and verify the remaining feature rows are returned.
3. Open `http://localhost:8080/` in a browser:
   - Verify the **Feature Execution Summary** section renders with columns `#`, `Feature`, `Users`, `Agents`, `Status`, `Execution Time`, `Commands Executed`, and `Last Execution`.
   - Verify `Completed` vs `In Progress` status badges, distinct user/agent lists, summed durations, and row numbering (`1..5` on page 1, `6..N` on page 2).
   - Switch the global **Time Period** selector (`1 Hour`, `1 Day`, `10 Days`, `30 Days`, `All Time`) and click **Reload** to confirm synchronized updates.
