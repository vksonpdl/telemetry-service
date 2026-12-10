# Quickstart Validation Guide: Event Store Persistence & Retrieval

**Feature**: `002-event-retrieval-api` | **Date**: 2026-12-10

## Prerequisites

- Java 17+
- Apache Maven (`mvn`)

## 1. Run Automated Tests

```powershell
mvn test
```

Expected: All unit, controller (`MockMvc`), store concurrency, and integration tests pass.

## 2. Start the Service Locally

```powershell
mvn spring-boot:run
```

The service listens on `http://localhost:8080`.

## 3. End-to-End Validation Scenarios

### Scenario A: Ingest Events and Retrieve All

1. Ingest two events with different `eventType` values and `metadata` payloads via `POST /api/v1/events`:

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/events" -ContentType "application/json" -Body '{"eventType":"ORDER_CREATED","sourceService":"order-service","severity":"INFO","durationMs":42,"metadata":{"message":"Order 1001 created","orderId":"1001"}}'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/events" -ContentType "application/json" -Body '{"eventType":"PAYMENT_FAILED","sourceService":"payment-service","severity":"ERROR","metadata":{"message":"Gateway timeout"}}'
```

2. Retrieve all stored events:

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/api/v1/events"
```

Expected: HTTP `200 OK` with a JSON array containing both `TelemetryEvent` objects in chronological order, including full `metadata`, `eventId`, `traceId`, and `recordedAt`.

### Scenario B: Filter by `eventType`

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/api/v1/events?eventType=PAYMENT_FAILED"
```

Expected: HTTP `200 OK` with only the `PAYMENT_FAILED` event(s).

### Scenario C: Blank `eventType` Filter Rejected

```powershell
curl.exe -i "http://localhost:8080/api/v1/events?eventType=%20"
```

Expected: HTTP `400 Bad Request` with JSON body `{"errorCode":"VALIDATION_ERROR","errorMessage":"..."}`.

### Scenario D: Retrieve Single Event by `eventId`

1. Use an `eventId` returned from Scenario A:

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/api/v1/events/<eventId>"
```

Expected: HTTP `200 OK` with the matching `TelemetryEvent` JSON object.

2. Query a non-existent `eventId`:

```powershell
curl.exe -i "http://localhost:8080/api/v1/events/non-existent-id"
```

Expected: HTTP `404 Not Found` with JSON body `{"errorCode":"EVENT_NOT_FOUND","errorMessage":"..."}`.

## References

- Data model: [data-model.md](data-model.md)
- API contract: [openapi.yaml](contracts/openapi.yaml)
