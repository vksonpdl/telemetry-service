# Data Model: Telemetry Observability Single Page Dashboard

**Feature**: `004-telemetry-observability-dashboard` | **Date**: 2026-12-11

## Entities

### 1. `TelemetryEvent` (Existing — Unchanged)

Represents an immutable ingested telemetry event stored in `InMemoryEventStore`.

| Field | Type | Nullable | Notes |
|---|---|---|---|
| `eventId` | `String` (UUID) | No | Unique event identifier |
| `eventType` | `String` | No | Event category (e.g., `speckit.specify.completed`) |
| `sourceService` | `String` | No | Originating service or CLI/agent name |
| `severity` | `Severity` (`INFO`, `WARN`, `ERROR`) | No | Log/event severity |
| `durationMs` | `Long` | Yes | Optional operation duration in milliseconds |
| `metadata` | `Map<String, Object>` | No (empty map if omitted) | Arbitrary key-value context (`user`, `runtime`, `feature`, `agent`, `repo`, `error`, etc.) |
| `traceId` | `String` | No | Distributed trace identifier |
| `recordedAt` | `Instant` | No | Server-assigned UTC ingestion timestamp |

### 2. `DashboardResponse` (New)

Aggregated single-round-trip projection returned by `GET /api/v1/events?view=dashboard`.

| Field | Type | Nullable | Description |
|---|---|---|---|
| `period` | `String` | Yes | Resolved period label (`1h`, `1d`, `10d`, `30d`) when `period` is used, or `custom` when `since` is used |
| `since` | `Instant` | No | Inclusive UTC cutoff timestamp applied to `recordedAt` |
| `generatedAt` | `Instant` | No | Server UTC timestamp when the projection was computed |
| `topUsers` | `List<TopUserCount>` | No | Up to 5 entries sorted by `count` descending, then `user` ascending |
| `slowestEvents` | `List<TelemetryEvent>` | No | Up to 5 events with non-null `durationMs`, sorted by `durationMs` descending, then `recordedAt` descending |
| `errors` | `ErrorPageResponse` | No | Paginated slice of `ERROR` events sorted by `recordedAt` descending |

### 3. `TopUserCount` (New)

| Field | Type | Nullable | Description |
|---|---|---|---|
| `user` | `String` | No | `metadata.user` value, or `"Anonymous / Unknown"` if null/missing/blank |
| `count` | `long` | No | Number of events for this user within the selected time window |

### 4. `ErrorPageResponse` (New)

| Field | Type | Nullable | Description |
|---|---|---|---|
| `content` | `List<TelemetryEvent>` | No | Up to 5 `ERROR`-severity events for the requested page |
| `page` | `int` | No | 0-based current page index |
| `size` | `int` | No | Fixed page size (`5`) |
| `totalElements` | `long` | No | Total matching `ERROR` events in the time window |
| `totalPages` | `int` | No | Total pages (`ceil(totalElements / 5)`, `0` when `totalElements == 0`) |

## Validation Rules

- `period`: If provided, must be one of `1h`, `1d`, `10d`, `30d` (case-sensitive). Otherwise `400 Bad Request` (`VALIDATION_ERROR`).
- `since`: If provided, must be a valid ISO-8601 `Instant` string (e.g., `2026-12-11T00:00:00Z`). Otherwise `400 Bad Request` (`VALIDATION_ERROR`).
- `period` and `since`: Cannot both be provided in the same request (`400 Bad Request`, `VALIDATION_ERROR`).
- `view`: If provided, only `dashboard` is supported. Any other value returns `400 Bad Request` (`VALIDATION_ERROR`).
- `page`: Must be `>= 0` (defaults to `0`). Negative values return `400 Bad Request` (`VALIDATION_ERROR`).
