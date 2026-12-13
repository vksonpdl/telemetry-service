# Research: All-Time Period Option for Telemetry Observability

**Feature**: `007-all-time-period-option` | **Date**: 2026-12-13

## 1. Backend Period Resolution & Store Behavior

- **Finding**: In `EventIngestionService.java`:
  - `PERIOD_DURATIONS` currently maps `"1h"`, `"1d"`, `"10d"`, and `"30d"` to `Duration` instances.
  - `resolveCutoff(String period, String since, boolean defaultToOneDay)` already checks `if (period != null && since != null)` and throws `IllegalArgumentException("Parameters 'period' and 'since' are mutually exclusive")`, which `GlobalExceptionHandler` maps to a `400 Bad Request` JSON payload with `errorCode` and `errorMessage`.
  - When `period` is `"all"`, `resolveCutoff` should return `null` (meaning no lower-bound `recorded_at` cutoff), **without** falling back to `defaultToOneDay` (`1d`).
  - In `getEvents(String eventType, String period, String since, String metadata)`, when `cutoff == null && metadataFilter.isEmpty()`, it delegates directly to `eventStore.getAllEvents()` or `eventStore.getEventsByType(eventType)`. When `metadataFilter` is non-empty and `cutoff == null`, `eventStore.getEventsSince(null, eventType, metadataFilter)` is called.
  - In `getDashboard(String period, String since, int page)`, `resolvedPeriod` is set to `"all"` when `period` is `"all"`, and `cutoff` is `null`.
- **Decision**: Add `"all"` as an explicit recognized period token in `EventIngestionService` (`ALL_TIME_PERIOD = "all"`), returning `null` from `resolveCutoff` when `"all".equals(period)` (after the `period != null && since != null` mutual-exclusivity check). Update the invalid-period error message to list `1h, 1d, 10d, 30d, all`.
- **Rationale**: Minimal, cohesive change that preserves strict validation, mutual exclusivity with `since`, and existing `1d` default when `period` is omitted (`null`).
- **Alternatives considered**:
  - Using a sentinel timestamp such as `Instant.EPOCH` (`1970-01-01T00:00:00Z`) instead of `null`: Rejected because `null` is already the native unbounded contract in both `PostgresEventStore` and `InMemoryEventStore` (omits the `WHERE recorded_at >= :since` predicate completely, avoiding unnecessary index/predicate evaluation and accurately returning `since: null` in `DashboardResponse`).
  - Making `period` case-insensitive (`ALL`, `All`): Rejected to stay consistent with existing exact lowercase tokens (`1h`, `1d`, `10d`, `30d`).

## 2. Storage Query Efficiency (PostgreSQL & In-Memory)

- **Finding**:
  - `PostgresEventStore.getDashboardSummary(Instant since, String periodLabel, int page)` builds `sinceClause = ""` when `since == null`, omitting `recorded_at >= :since` from `queryTopUsers`, `querySlowestEvents`, and `queryErrorPage`.
  - `PostgresEventStore.getEventsSince(Instant since, ...)` omits `recorded_at >= :since` when `since == null`.
  - `InMemoryEventStore.getDashboardSummary` and `getEventsSince` check `since == null` and process all events in `events` without filtering by `recordedAt`.
  - Existing Flyway migration `V1__create_telemetry_events_table.sql` already defines indexes supporting `severity`, `duration_ms`, `recorded_at`, and `metadata` queries; dashboard queries use SQL `LIMIT 5` for `topUsers` and `slowestEvents` and `LIMIT 5 OFFSET ...` for `errors`.
- **Decision**: No schema migration or `EventStore` interface change is required. Verify `since == null` behavior in both `InMemoryEventStoreTest` and `PostgresEventStoreIntegrationTest` (with events older than 30 days).
- **Rationale**: Both store implementations already natively support `since == null` for unbounded queries while keeping response sizes bounded via `LIMIT 5`.

## 3. Dashboard Frontend (`index.html` & `app.js`)

- **Finding**:
  - `src/main/resources/static/index.html` defines `<select id="period-select">` with options `1h`, `1d` (selected), `10d`, `30d`.
  - `src/main/resources/static/app.js` defines `PERIOD_LABELS` and renders empty-state messages as:
    - Top Users: `No user activity recorded in the last ${PERIOD_LABELS[state.period] || state.period}.`
    - Slowest Operations: `No timed operations recorded in the last ${PERIOD_LABELS[state.period] || state.period}.`
    - Error Event Log: `No errors recorded in the last ${PERIOD_LABELS[state.period] || state.period}.`
  - Window badges (`usersWindowBadge`, `slowestWindowBadge`) display `state.period` (e.g., `1d`, `30d`). Displaying `"all time"` or `"all"` in the badge is clean; using `"all"` or `"All Time"` can be consistent with `1h`/`1d` or readable. Using `"all time"` (or `"all"`) in badges and non-windowed empty-state text (`"No user activity recorded."`, `"No timed operations recorded."`, `"No errors recorded."`) when `state.period === "all"` avoids awkward phrasing like *"in the last all time"*.
  - Changing `#period-select` already resets `state.page = 0` and triggers `loadDashboard()`.
- **Decision**:
  - Add `<option value="all">All Time</option>` to `#period-select` in `index.html`, keeping `1d` (`1 Day`) as `selected`.
  - Update `app.js` to handle `state.period === "all"` cleanly in `PERIOD_LABELS` and empty-state rendering (omitting `"in the last ..."` for `all`).
- **Rationale**: Directly satisfies FR-001, FR-004, and FR-005 without altering the existing layout or bounded-window phrasing.
