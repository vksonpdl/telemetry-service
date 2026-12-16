# Quickstart Validation Guide: Async Event Ingestion

**Feature**: `012-async-event-ingestion` | **Date**: 2026-12-14

## Prerequisites

- Java 17 and Apache Maven (`mvn` or `mvnw`)
- PostgreSQL (or `TELEMETRY_STORE_TYPE=memory` for local/in-memory testing)

## 1. Run Automated Test Suite

```powershell
mvn test
```

Expected outcome:
- All JUnit 5 unit and integration tests pass, verifying:
  - Immediate `202 Accepted` response even when `EventStore.record(...)` is artificially delayed.
  - Synchronous `400 Bad Request` (`errorCode`, `errorMessage`) for invalid payloads without invoking `EventStore.record(...)`.
  - Background persistence completes asynchronously and updates `EventStore` and `telemetry_events_ingested_total`.
  - Background `EventStore` exceptions are isolated, logged with `traceId`/`spanId`, and recorded via `telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}`.

## 2. Manual End-to-End Verification (In-Memory Store)

Start the service locally:

```powershell
$env:TELEMETRY_STORE_TYPE="memory"
mvn spring-boot:run
```

Submit a valid event:

```powershell
curl.exe -i -X POST http://localhost:8080/api/v1/events `
  -H "Content-Type: application/json" `
  -d '{"eventType":"USER_LOGIN","sourceService":"auth-service","severity":"INFO","durationMs":25}'
```

Expected outcome:
- Immediate `HTTP/1.1 202 Accepted` with `eventId`, `traceId`, `status: "ACCEPTED"`, and `recordedAt`.
- Querying `GET http://localhost:8080/api/v1/events/{eventId}` returns the persisted event once background ingestion completes.
- Querying `GET http://localhost:8080/actuator/prometheus` shows `telemetry_events_ingested_total`, `telemetry_event_processing_duration`, and `telemetry_api_request_duration`.

Submit an invalid event:

```powershell
curl.exe -i -X POST http://localhost:8080/api/v1/events `
  -H "Content-Type: application/json" `
  -d '{"eventType":"","sourceService":"auth-service","severity":"INVALID"}'
```

Expected outcome:
- Immediate `HTTP/1.1 400 Bad Request` with `errorCode` and `errorMessage`.
- `telemetry_events_errors_total` increments for the validation error code; no background ingestion occurs.
