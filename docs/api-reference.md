# Functionalities & REST API Reference

[← Back to README](../README.md)

All endpoints consume and produce `application/json`.

## Standardized Error Contract

All error responses return a uniform JSON payload (`ErrorResponse`):

```json
{
  "errorCode": "VALIDATION_ERROR",
  "errorMessage": "eventType is required and must not be blank"
}
```

| `errorCode` | HTTP Status | Trigger |
|---|---|---|
| `VALIDATION_ERROR` | `400 Bad Request` | Missing/blank required fields, negative `durationMs`, or blank `eventType` query param |
| `INVALID_SEVERITY` | `400 Bad Request` | `severity` value is not one of `INFO`, `WARN`, `ERROR` |
| `MALFORMED_JSON` | `400 Bad Request` | Unparseable or structurally invalid JSON body |
| `EVENT_NOT_FOUND` | `404 Not Found` | No event exists for the requested `eventId` |
| `QUEUE_FULL` | `503 Service Unavailable` | Bounded background ingestion queue is saturated |
| `STORAGE_UNAVAILABLE` | `503 Service Unavailable` | PostgreSQL database is unreachable, timed out, or failed a query |
| `INTERNAL_ERROR` | `500 Internal Server Error` | Unexpected unhandled server error |

---

## 1. Ingest Telemetry Event (`POST /api/v1/events`)

Synchronously validates the application telemetry event payload, attaches the active `traceId`, immediately returns `202 Accepted` (`EventIngestionResponse`), and persists the event to `EventStore` asynchronously in the background with trace correlation and custom metrics. If the bounded background queue is full, excess requests are rejected synchronously with `503 Service Unavailable` (`QUEUE_FULL`).

- **Request Body** (`EventIngestionRequest`):
  - `eventType` (`string`, required, non-blank)
  - `sourceService` (`string`, required, non-blank)
  - `severity` (`string`, required, allowed values: `INFO`, `WARN`, `ERROR`)
  - `durationMs` (`number`, optional, must be `>= 0`)
  - `metadata` (`object`, optional, arbitrary key-value map)

**Example Request**:

```bash
curl -s -X POST http://localhost:8080/api/v1/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventType": "USER_LOGIN",
    "sourceService": "auth-service",
    "severity": "INFO",
    "durationMs": 42,
    "metadata": {
      "region": "us-east-1",
      "method": "oauth2"
    }
  }'
```

**Success Response (`202 Accepted`)**:

```json
{
  "eventId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "traceId": "67a9f2c8b1e4d3a09876543210fedcba",
  "status": "ACCEPTED",
  "recordedAt": "2026-12-10T10:30:00.123456Z"
}
```

**Validation Error Response (`400 Bad Request`)**:

```json
{
  "errorCode": "INVALID_SEVERITY",
  "errorMessage": "Invalid severity value. Allowed values: INFO, WARN, ERROR"
}
```

---

## 2. List Telemetry Events (`GET /api/v1/events`)

Returns persisted telemetry events in chronological order, or an aggregated dashboard projection when `view=dashboard` is specified.

- **Query Parameters**:
  - `eventType` (`string`, optional): Exact match filter (list mode). Passing a blank string returns `400 Bad Request` (`VALIDATION_ERROR`).
  - `period` (`string`, optional): Rolling lookback window (`1h`, `1d`, `10d`, `30d`) or `all` for the complete stored dataset (mutually exclusive with `since`). Defaults to `1d` when `view=dashboard` is used without `since`.
  - `since` (`string`, optional): ISO-8601 UTC lower-bound timestamp (mutually exclusive with `period`).
  - `metadata` (`string`, optional): `key=value` `JSONB` containment filter (list mode, e.g., `metadata=user=alice`). Malformed values return `400 Bad Request` (`VALIDATION_ERROR`).
  - `view` (`string`, optional): Set to `dashboard` to return `DashboardResponse` (`topUsers`, 5-item paginated `errors`, and 5-item paginated `features`).
  - `page` (`integer`, optional, default `0`): 0-based page index for `errors` when `view=dashboard` (must be `>= 0`).
  - `featurePage` (`integer`, optional, default `0`): 0-based page index for `features` when `view=dashboard` (must be `>= 0`).

**Example Requests**:

```bash
# List all events
curl -s http://localhost:8080/api/v1/events

# Filter by exact eventType and rolling period
curl -s "http://localhost:8080/api/v1/events?eventType=USER_LOGIN&period=1d"

# Filter by metadata key=value (JSONB GIN index)
curl -s "http://localhost:8080/api/v1/events?metadata=user=alice"

# Fetch aggregated dashboard projection (page 0 of errors and features)
curl -s "http://localhost:8080/api/v1/events?view=dashboard&period=1d&page=0&featurePage=0"

# Fetch aggregated dashboard projection across all stored events
curl -s "http://localhost:8080/api/v1/events?view=dashboard&period=all&page=0"
```

**Success Response (`200 OK`)**:

```json
[
  {
    "eventId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "eventType": "USER_LOGIN",
    "sourceService": "auth-service",
    "severity": "INFO",
    "durationMs": 42,
    "metadata": {
      "region": "us-east-1",
      "method": "oauth2"
    },
    "traceId": "67a9f2c8b1e4d3a09876543210fedcba",
    "recordedAt": "2026-12-10T10:30:00.123456Z"
  }
]
```

---

## 3. Get Telemetry Event by ID (`GET /api/v1/events/{eventId}`)

Retrieves a single persisted telemetry event by its unique `eventId`.

**Example Request**:

```bash
curl -s http://localhost:8080/api/v1/events/d290f1ee-6c54-4b01-90e6-d701748f0851
```

**Success Response (`200 OK`)**:

```json
{
  "eventId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "eventType": "USER_LOGIN",
  "sourceService": "auth-service",
  "severity": "INFO",
  "durationMs": 42,
  "metadata": {
    "region": "us-east-1",
    "method": "oauth2"
  },
  "traceId": "67a9f2c8b1e4d3a09876543210fedcba",
  "recordedAt": "2026-12-10T10:30:00.123456Z"
}
```

**Not Found Response (`404 Not Found`)**:

```json
{
  "errorCode": "EVENT_NOT_FOUND",
  "errorMessage": "Event not found for id: d290f1ee-6c54-4b01-90e6-d701748f0851"
}
```

---

## 4. Get Aggregated Event Summary (`GET /api/v1/events/summary`)

Returns a point-in-time snapshot of total ingested events and counts grouped by `eventType` and `severity`.

**Example Request**:

```bash
curl -s http://localhost:8080/api/v1/events/summary
```

**Success Response (`200 OK`)**:

```json
{
  "totalEvents": 3,
  "byEventType": {
    "USER_LOGIN": {
      "INFO": 2,
      "WARN": 1
    }
  }
}
```
