# API Contract: Dashboard Feature Execution Summary

**Feature**: `008-dashboard-features-table`  
**Endpoint**: `GET /api/v1/events`

## Request

Query parameters when `view=dashboard`:

| Parameter | Type | Required | Default | Validation |
|-----------|------|----------|---------|------------|
| `view` | `String` | Yes (for dashboard mode) | — | Must equal `"dashboard"` |
| `period` | `String` | No | `"1d"` (when `since` omitted) | One of `1h`, `1d`, `10d`, `30d`, `all` |
| `since` | `String` (ISO-8601) | No | — | Valid ISO-8601 instant; mutually exclusive with `period` |
| `page` | `int` | No | `0` | `>= 0` (page index for `errors`) |
| `featurePage` | `int` | No | `0` | `>= 0` (page index for `features`) |

## Success Response (`200 OK`, `application/json`)

Existing fields (`period`, `since`, `generatedAt`, `topUsers`, `slowestEvents`, `errors`) are preserved unchanged. The `features` object is added:

```json
{
  "period": "1d",
  "since": "2026-12-12T10:51:00Z",
  "generatedAt": "2026-12-13T10:51:00Z",
  "topUsers": [],
  "slowestEvents": [],
  "errors": {
    "content": [],
    "page": 0,
    "size": 5,
    "totalElements": 0,
    "totalPages": 0
  },
  "features": {
    "content": [
      {
        "feature": "008-dashboard-features-table",
        "users": ["alice", "bob"],
        "agents": ["antigravity", "copilot"],
        "status": "Completed",
        "totalDurationMs": 14520,
        "commandCount": 6,
        "lastExecution": "2026-12-13T10:50:12Z"
      },
      {
        "feature": "Unspecified",
        "users": ["alice"],
        "agents": ["antigravity"],
        "status": "In Progress",
        "totalDurationMs": 320,
        "commandCount": 1,
        "lastExecution": "2026-12-13T09:15:00Z"
      }
    ],
    "page": 0,
    "size": 5,
    "totalElements": 2,
    "totalPages": 1
  }
}
```

## Error Response (`400 Bad Request`, `application/json`)

When `featurePage < 0` (or any existing query parameter validation fails):

```json
{
  "errorCode": "INVALID_ARGUMENT",
  "errorMessage": "featurePage index must be non-negative"
}
```
