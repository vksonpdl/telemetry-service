# API & UI Contracts: Telemetry Observability Single Page Dashboard

**Feature**: `004-telemetry-observability-dashboard` | **Date**: 2026-12-11

## 1. `GET /api/v1/events` (Enhanced)

### Mode A: Standard List Mode (Backward Compatible)

**Request**:
`GET /api/v1/events`  
Optional query parameters:
- `eventType` (string, non-blank): Exact match filter on `eventType`.
- `period` (enum: `1h` | `1d` | `10d` | `30d`): Rolling lookback window evaluated against `recordedAt`.
- `since` (ISO-8601 UTC timestamp): Inclusive lower bound evaluated against `recordedAt`.

**Response (`200 OK`, `application/json`)**:
JSON array of `TelemetryEvent` objects (`List<TelemetryEvent>`), identical in schema to the existing contract.

---

### Mode B: Dashboard Aggregated Mode

**Request**:
`GET /api/v1/events?view=dashboard&period=1d&page=0`  
Query parameters:
- `view=dashboard` (required for dashboard mode)
- `period` (optional, default `1d` when neither `period` nor `since` is provided): `1h`, `1d`, `10d`, `30d`
- `since` (optional, mutually exclusive with `period`): ISO-8601 timestamp
- `page` (optional, default `0`, must be `>= 0`): 0-based page index for `errors` (fixed page size `5`)

**Response (`200 OK`, `application/json`)**:
```json
{
  "period": "1d",
  "since": "2026-12-10T10:00:00Z",
  "generatedAt": "2026-12-11T10:00:00Z",
  "topUsers": [
    { "user": "alice@example.com", "count": 42 },
    { "user": "Anonymous / Unknown", "count": 7 }
  ],
  "slowestEvents": [
    {
      "eventId": "550e8400-e29b-41d4-a716-446655440000",
      "eventType": "speckit.plan.completed",
      "sourceService": "speckit-cli",
      "severity": "INFO",
      "durationMs": 1420,
      "metadata": {
        "user": "alice@example.com",
        "runtime": "powershell",
        "feature": "004-telemetry-observability-dashboard",
        "agent": "antigravity",
        "repo": "telemetry-service"
      },
      "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
      "recordedAt": "2026-12-11T09:58:12Z"
    }
  ],
  "errors": {
    "content": [
      {
        "eventId": "660e8400-e29b-41d4-a716-446655440001",
        "eventType": "speckit.hook.failed",
        "sourceService": "speckit-cli",
        "severity": "ERROR",
        "durationMs": 310,
        "metadata": {
          "user": "bob@example.com",
          "runtime": "powershell",
          "feature": "004-telemetry-observability-dashboard",
          "agent": "antigravity",
          "repo": "telemetry-service",
          "error": "TimeoutException: OTLP sink unreachable"
        },
        "traceId": "4bf92f3577b34da6a3ce929d0e0e4737",
        "recordedAt": "2026-12-11T09:59:01Z"
      }
    ],
    "page": 0,
    "size": 5,
    "totalElements": 12,
    "totalPages": 3
  }
}
```

### Error Responses (`400 Bad Request`, `application/json`)

All validation errors return the standardized `ErrorResponse` contract:
```json
{
  "errorCode": "VALIDATION_ERROR",
  "errorMessage": "Invalid period '7d'. Allowed values: 1h, 1d, 10d, 30d"
}
```

## 2. Static SPA Route (`GET /`)

- **Route**: `GET /` (serves `src/main/resources/static/index.html`)
- **UI Elements**:
  - Sticky header: Title (`Spec Kit Telemetry Observability`), status badge (`Connected` / `Disconnected`), period selector (`1 Hour` -> `1h`, `1 Day` -> `1d` default, `10 Days` -> `10d`, `30 Days` -> `30d`), `Last Updated` timestamp, `Reload` button.
  - Top row (40% / 60% desktop split):
    - **Top 5 Active Users**: Horizontal bar chart / ranked leaderboard.
    - **Top 5 Slowest Operations**: Table with `durationMs`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`.
  - Bottom row (100% width):
    - **Error Event Log**: Table with `recordedAt`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`, `metadata.error` (truncated with expandable detail popover/modal), plus pagination (`Page X of Y`, `Previous`, `Next`).
