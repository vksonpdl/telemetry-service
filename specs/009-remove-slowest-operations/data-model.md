# Data Model: Remove Top 5 Slowest Operations from Dashboard

**Feature**: `009-remove-slowest-operations`
**Date**: 2026-12-13

## Entities

### `DashboardResponse` (Updated)

Aggregated single-round-trip projection returned by `GET /api/v1/events?view=dashboard`.

| Field | Type | Nullable | Description | Change |
|-------|------|----------|-------------|--------|
| `period` | `String` | No | Selected time window (`1h`, `1d`, `7d`, `30d`, `all`) | Unchanged |
| `since` | `Instant` | Yes | Inclusive lower timestamp bound (`null` when `period=all`) | Unchanged |
| `generatedAt` | `Instant` | No | Server UTC timestamp when summary was computed | Unchanged |
| `topUsers` | `List<TopUserCount>` | No | Top 5 active users ranked by event count descending | Unchanged |
| ~~`slowestEvents`~~ | ~~`List<TelemetryEvent>`~~ | — | ~~Top 5 slowest operations~~ | **Removed** |
| `errors` | `ErrorPageResponse` | No | Paginated error events (5 per page, newest first) | Unchanged |
| `features` | `FeatureSummaryPageResponse` | No | Paginated feature execution summaries (ordered by last execution) | Unchanged |

### `TelemetryEvent` (Unchanged)

Individual recorded telemetry event returned by raw event endpoints (`POST /api/v1/events`, `GET /api/v1/events`) and inside `DashboardResponse.errors.items`.

- Retains `durationMs` (`Long`, nullable) and all other existing fields (`eventId`, `eventType`, `serviceName`, `operation`, `userId`, `status`, `errorCode`, `errorMessage`, `metadata`, `traceId`, `spanId`, `occurredAt`, `recordedAt`).
- No database schema or Flyway migration changes are required; `telemetry_events.duration_ms` remains intact.
