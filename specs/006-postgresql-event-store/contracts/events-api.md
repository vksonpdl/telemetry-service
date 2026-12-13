# API & Health Contracts: PostgreSQL Event Store

**Feature**: `006-postgresql-event-store`  
**Date**: 2026-12-12

## 1. Event Retrieval Endpoint (`GET /api/v1/events`)

Extends the existing `GET /api/v1/events` endpoint with an optional `metadata` filter parameter while preserving all existing parameters (`eventType`, `period`, `since`, `view`, `page`).

### Query Parameters

| Parameter | Type | Required | Format / Validation |
|-----------|------|----------|---------------------|
| `eventType` | `string` | No | Exact event type match |
| `period` | `string` | No | `1h`, `1d`, `10d`, `30d` (mutually exclusive with `since`) |
| `since` | `string` | No | ISO-8601 instant (mutually exclusive with `period`) |
| `metadata` | `string` | No | `key=value` (splits on first `=`; non-blank key and non-empty value required) |
| `view` | `string` | No | `dashboard` |
| `page` | `integer` | No | `>= 0` (default `0`, used with `view=dashboard`) |

### Malformed `metadata` Parameter Error (`400 Bad Request`)

When `metadata` is provided without `=`, with a blank key (e.g., `=value`), or with an empty value (e.g., `key=`):

```json
{
  "errorCode": "VALIDATION_ERROR",
  "errorMessage": "Invalid metadata filter. Expected format: key=value"
}
```

## 2. Database Unavailability Error Contract (`503 Service Unavailable`)

Applies to all `/api/v1/events/**` endpoints (`POST /api/v1/events`, `GET /api/v1/events`, `GET /api/v1/events/summary`, `GET /api/v1/events/{eventId}`) when PostgreSQL is unreachable, times out, or throws a `DataAccessException`.

- **HTTP Status**: `503 Service Unavailable`
- **Content-Type**: `application/json`
- **Body**:

```json
{
  "errorCode": "STORAGE_UNAVAILABLE",
  "errorMessage": "Telemetry storage is temporarily unavailable"
}
```

- **Observability**:
  - Increments `telemetry.errors.total{errorCode="STORAGE_UNAVAILABLE"}`
  - Records `telemetry.endpoint.requests{endpoint="...",outcome="error",errorCode="STORAGE_UNAVAILABLE"}`
  - Emits structured log with `traceId` and `spanId`.

## 3. Health & Readiness Endpoint (`GET /actuator/health`)

- **When PostgreSQL is reachable**: HTTP `200 OK`, `status: "UP"`, with `components.db.status: "UP"` (`database: "PostgreSQL"`).
- **When PostgreSQL is unreachable**: HTTP `503 Service Unavailable`, `status: "DOWN"`, with `components.db.status: "DOWN"`.
