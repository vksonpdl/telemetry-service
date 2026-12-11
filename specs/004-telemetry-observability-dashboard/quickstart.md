# Quickstart Validation Guide: Telemetry Observability Single Page Dashboard

**Feature**: `004-telemetry-observability-dashboard` | **Date**: 2026-12-11

## Prerequisites

- Java 17 and Apache Maven (`mvn`) installed.
- Working directory: repository root (`telemetry-service`).

## 1. Run Automated Test Suite

```powershell
mvn test
```

**Expected**: All unit and integration tests pass, including dashboard aggregation, time-window filtering (`1h`, `1d`, `10d`, `30d`), 5-row error pagination, standardized `errorCode`/`errorMessage` validation errors, backward-compatible `GET /api/v1/events`, and static `/` serving.

## 2. Start the Service Locally

```powershell
mvn spring-boot:run
```

## 3. Seed Sample Telemetry Events

Send a mix of `INFO` and `ERROR` events with `durationMs` and `metadata` fields to `POST /api/v1/events`:

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/events" -ContentType "application/json" -Body '{"eventType":"speckit.plan.completed","sourceService":"speckit-cli","severity":"INFO","durationMs":1420,"metadata":{"user":"alice@example.com","runtime":"powershell","feature":"004-telemetry-observability-dashboard","agent":"antigravity","repo":"telemetry-service"}}'

Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/events" -ContentType "application/json" -Body '{"eventType":"speckit.hook.failed","sourceService":"speckit-cli","severity":"ERROR","durationMs":310,"metadata":{"user":"bob@example.com","runtime":"powershell","feature":"004-telemetry-observability-dashboard","agent":"antigravity","repo":"telemetry-service","error":"Hook script exited with code 1"}}'
```

## 4. Validate API & Dashboard UI

1. **Dashboard API**: Request `GET http://localhost:8080/api/v1/events?view=dashboard&period=1d&page=0` and verify `topUsers`, `slowestEvents`, and `errors` (`size: 5`, `totalElements`, `totalPages`).
2. **Backward Compatibility**: Request `GET http://localhost:8080/api/v1/events` with no query parameters and verify it returns a JSON array of `TelemetryEvent` objects.
3. **Single Page Dashboard**: Open `http://localhost:8080/` in a browser:
   - Verify the header displays `Spec Kit Telemetry Observability`, `Connected` badge, period selector defaulting to `1 Day`, `Last Updated` timestamp, and `Reload` button.
   - Switch between `1 Hour`, `1 Day`, `10 Days`, and `30 Days` and click `Reload` to confirm all three widgets update synchronously.
   - Verify **Top 5 Active Users**, **Top 5 Slowest Operations**, and **Error Event Log** (5 rows/page pagination and expandable error details).
