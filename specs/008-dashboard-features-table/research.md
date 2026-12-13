# Research: Spec Kit Feature Execution Summary Table

**Feature**: `008-dashboard-features-table`  
**Date**: 2026-12-13

## Research Decisions

### 1. Server-Side Aggregation vs. Client-Side Grouping
- **Decision**: Compute the Feature Execution Summary aggregation and pagination server-side inside `EventStore` (`PostgresEventStore` and `InMemoryEventStore`), exposed through the existing `GET /api/v1/events?view=dashboard` endpoint.
- **Rationale**: The existing dashboard architecture (`004-telemetry-observability-dashboard`) already avoids transferring unbounded raw event logs to the browser by computing `topUsers`, `slowestEvents`, and paginated `errors` in a single round-trip. Computing feature summaries server-side (via SQL `GROUP BY` / window functions in PostgreSQL and stream grouping in `InMemoryEventStore`) keeps response payloads small, maintains fast rendering for `30d` and `all` periods, and guarantees identical semantics across both stores.
- **Alternatives considered**: Fetching all raw events via `GET /api/v1/events?period=...` and grouping in `app.js` — rejected because it degrades browser memory and network latency as event volume grows, contradicting the existing dashboard design.

### 2. Independent Pagination Parameter (`featurePage`)
- **Decision**: Add an optional `featurePage` query parameter (default `0`, 0-indexed, validated `>= 0`) to `GET /api/v1/events?view=dashboard`, returning a `features` paginated slice (`content`, `page`, `size`, `totalElements`, `totalPages`) in `DashboardResponse` alongside `errors`.
- **Rationale**: The dashboard displays two independent paginated tables: the new Feature Execution Summary table and the existing Error Event Log. Using `featurePage` for the features table while preserving `page` for `errors` ensures paging one table does not reset or corrupt the other, while maintaining 100% backward compatibility for existing `view=dashboard` callers that omit `featurePage`.
- **Alternatives considered**: Sharing the single `page` parameter across both tables — rejected because navigating to page 2 of features when only 1 page of errors exists would show an empty error page.

### 3. Feature Grouping Key & `"Unspecified"` Fallback
- **Decision**: Group events by `COALESCE(NULLIF(BTRIM(metadata->>'feature'), ''), 'Unspecified')` in PostgreSQL (and equivalent null/blank normalization in `InMemoryEventStore`).
- **Rationale**: Directly implements the clarified requirement that events with null, missing, or blank `metadata.feature` are grouped into a single `"Unspecified"` row rather than creating separate blank/null groups or being dropped.
- **Alternatives considered**: Filtering out events without `metadata.feature` — rejected during `/speckit-clarify` in favor of `"Unspecified"`.

### 4. Deterministic Latest-Event Status Derivation
- **Decision**: Determine each feature group's `status` from the event with the maximum `recordedAt` timestamp in the group. If multiple events share the exact same maximum `recordedAt`, treat the group as `Completed` if any event at that maximum `recordedAt` has `eventType = 'SPECKIT_IMPLEMENT'` and `severity = 'INFO'` (deterministic tie-break). Otherwise, set `status` to `In Progress`.
- **Rationale**: In PostgreSQL, `BOOL_OR(event_type = 'SPECKIT_IMPLEMENT' AND severity = 'INFO') FILTER (WHERE recorded_at = max_recorded_at)` or a `ROW_NUMBER()` / `DISTINCT ON` ordered by `recorded_at DESC, (event_type = 'SPECKIT_IMPLEMENT' AND severity = 'INFO') DESC` guarantees deterministic results even when two events share the same timestamp.
- **Alternatives considered**: Arbitrary tie-breaking on `event_id` — rejected because it could produce non-deterministic status flips on identical timestamps.

### 5. Distinct Lists & Duration Summation
- **Decision**:
  - Collect distinct non-blank `metadata.user` and `metadata.agent` values per feature group, sorted alphabetically for deterministic display.
  - Sum `durationMs` across all events in each group using `COALESCE(duration_ms, 0)` (treating null/missing `durationMs` as `0`).
- **Rationale**: Sorting distinct lists alphabetically avoids random ordering across SQL queries and makes test assertions deterministic. Treating missing `durationMs` as `0` prevents null propagation in `SUM()`.
- **Alternatives considered**: Preserving insertion order of distinct users/agents — rejected because SQL `ARRAY_AGG(DISTINCT ...)` order is clearer and deterministic when explicitly ordered.
