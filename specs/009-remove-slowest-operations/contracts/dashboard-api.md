# Interface Contract: Dashboard Summary & Event Retrieval

**Feature**: `009-remove-slowest-operations`
**Endpoint**: `GET /api/v1/events`
**Content-Type**: `application/json`

## Dashboard View (`?view=dashboard`)

### Request Query Parameters (Unchanged)

- `view=dashboard` (required for dashboard summary mode)
- `period` (optional, default `1d`): `1h` | `1d` | `7d` | `30d` | `all`
- `page` (optional, default `0`): non-negative integer for error log pagination
- `featurePage` (optional, default `0`): non-negative integer for feature execution summary pagination

### Response `200 OK` (Updated)

`slowestEvents` is removed from the JSON response. All other fields remain unchanged:

```json
{
  "period": "1d",
  "since": "2026-12-12T17:00:00Z",
  "generatedAt": "2026-12-13T17:00:00Z",
  "topUsers": [
    { "userId": "alice", "count": 42 }
  ],
  "errors": {
    "items": [],
    "page": 0,
    "pageSize": 5,
    "totalItems": 0,
    "totalPages": 0
  },
  "features": {
    "items": [],
    "page": 0,
    "pageSize": 10,
    "totalItems": 0,
    "totalPages": 0
  }
}
```

### Error Responses (Unchanged)

Standardized Constitution error payload (`400 Bad Request` on invalid parameters):

```json
{
  "errorCode": "INVALID_PARAMETER",
  "errorMessage": "..."
}
```

## Raw Event Ingestion & Retrieval (Unchanged)

- `POST /api/v1/events` continues to accept `durationMs` in the request payload.
- `GET /api/v1/events` (default raw view) continues to return `TelemetryEvent` items with `durationMs`.
