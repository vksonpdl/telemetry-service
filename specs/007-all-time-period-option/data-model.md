# Data Model: All-Time Period Option for Telemetry Observability

**Feature**: `007-all-time-period-option` | **Date**: 2026-12-13

## Entities & Value Objects

### 1. Time Period Selection (`period`)

Represents the requested temporal scope for event retrieval and dashboard aggregation.

| Value | UI Label | Cutoff Behavior | Default For |
|-------|----------|-----------------|-------------|
| `1h` | `1 Hour` | `recordedAt >= now - 1 hour` | — |
| `1d` | `1 Day` | `recordedAt >= now - 1 day` | Dashboard (`view=dashboard` when `period` and `since` omitted) |
| `10d` | `10 Days` | `recordedAt >= now - 10 days` | — |
| `30d` | `30 Days` | `recordedAt >= now - 30 days` | — |
| `all` | `All Time` | No lower-bound cutoff (`since = null`) | — |

**Validation Rules**:
- Allowed values for `period`: `1h`, `1d`, `10d`, `30d`, `all` (case-sensitive). Any other non-null value is rejected with `IllegalArgumentException` → HTTP `400 Bad Request` (`errorCode`, `errorMessage`).
- Mutual exclusivity: `period` (including `all`) MUST NOT be combined with `since`. Supplying both is rejected with `IllegalArgumentException` → HTTP `400 Bad Request` (`errorCode`, `errorMessage`).

### 2. Dashboard Summary (`DashboardResponse`)

Existing server-computed projection returned by `GET /api/v1/events?view=dashboard`.

| Field | Type | Behavior When `period=all` |
|-------|------|----------------------------|
| `period` | `String` | `"all"` |
| `since` | `Instant` (nullable) | `null` (no cutoff timestamp applied) |
| `generatedAt` | `Instant` | Current server timestamp when projection was computed |
| `topUsers` | `List<TopUserCount>` | Top 5 users across all stored events, descending by `count` (missing/null `metadata.user` mapped to `"Anonymous / Unknown"`) |
| `slowestEvents` | `List<TelemetryEvent>` | Top 5 events with non-null `durationMs` across all stored events, descending by `durationMs` |
| `errors` | `ErrorPageResponse` | Page of up to 5 `ERROR`-severity events across all stored events, ordered by `recordedAt` descending (`page`, `size`, `totalElements`, `totalPages`) |

### 3. Telemetry Event (`TelemetryEvent`)

Unchanged immutable stored entity (`telemetry_events` table). Standard list retrieval (`GET /api/v1/events?period=all` without `view=dashboard`) returns all stored `TelemetryEvent` records ordered by `recordedAt` ascending (optionally filtered by `eventType` and/or `metadata`).
