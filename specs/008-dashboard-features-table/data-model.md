# Data Model: Spec Kit Feature Execution Summary Table

**Feature**: `008-dashboard-features-table`  
**Date**: 2026-12-13

## Entities

### 1. `FeatureExecutionSummary` (Projection / View Model)
Represents a single aggregated row in the **Feature Execution Summary** table, derived from all `TelemetryEvent` records sharing the same normalized `metadata.feature` within the active `recordedAt` time window.

| Field | Type | Description | Rules / Constraints |
|-------|------|-------------|---------------------|
| `feature` | `String` | Feature identifier (`metadata.feature`) | Non-null; null/missing/blank `metadata.feature` normalizes to `"Unspecified"` |
| `users` | `List<String>` | Distinct `metadata.user` values in the group | Non-null list (empty if all events lack `metadata.user`); blank/null values excluded; sorted alphabetically |
| `agents` | `List<String>` | Distinct `metadata.agent` values in the group | Non-null list (empty if all events lack `metadata.agent`); blank/null values excluded; sorted alphabetically |
| `status` | `String` | Execution status of the feature group | `"Completed"` if the latest event (by `recordedAt`) has `eventType = "SPECKIT_IMPLEMENT"` and `severity = "INFO"`; otherwise `"In Progress"` |
| `totalDurationMs` | `long` | Sum of `durationMs` across all events in the group | Non-negative (`>= 0`); events with null `durationMs` contribute `0` |
| `commandCount` | `long` | Total number of telemetry events in the group | Positive integer (`>= 1`) |
| `lastExecution` | `Instant` | Latest `recordedAt` timestamp in the group | Used as primary sort key (descending) |

### 2. `FeatureSummaryPageResponse` (Paginated Slice)
Paginated container for `FeatureExecutionSummary` rows, mirroring `ErrorPageResponse`.

| Field | Type | Description | Rules / Constraints |
|-------|------|-------------|---------------------|
| `content` | `List<FeatureExecutionSummary>` | Feature summary rows for the current page | Max `size` items (5), ordered by `lastExecution` descending |
| `page` | `int` | Current 0-based page index | `>= 0` |
| `size` | `int` | Fixed page size | `5` (`EventStore.FEATURE_PAGE_SIZE`) |
| `totalElements` | `long` | Total number of distinct feature groups in the window | `>= 0` |
| `totalPages` | `int` | Total number of pages | `totalElements == 0 ? 0 : ceil(totalElements / size)` |

### 3. `DashboardResponse` (Extended)
Existing dashboard projection extended with the `features` slice:

| Field | Type | Description |
|-------|------|-------------|
| `period` | `String` | Active period label (`1h`, `1d`, `10d`, `30d`, `all`, or `custom`) |
| `since` | `Instant` | Lower-bound `recordedAt` cutoff (`null` for `all`) |
| `generatedAt` | `Instant` | Server generation timestamp |
| `topUsers` | `List<TopUserCount>` | Existing Top 5 Active Users |
| `slowestEvents` | `List<TelemetryEvent>` | Existing Top 5 Slowest Operations |
| `errors` | `ErrorPageResponse` | Existing paginated Error Event Log |
| `features` | `FeatureSummaryPageResponse` | **New**: Paginated Feature Execution Summary |

## UI Table Mapping

| Column # | Column Header | Source Field | Formatting / Empty Fallback |
|----------|---------------|--------------|-----------------------------|
| 1 | `#` | Computed: `page * size + rowIndex + 1` | 1-based integer |
| 2 | `Feature` | `feature` | Plain/monospace text (`"Unspecified"` when missing) |
| 3 | `Users` | `users` | Comma-separated or compact tags; `—` if empty |
| 4 | `Agents` | `agents` | Comma-separated or compact tags; `—` if empty |
| 5 | `Status` | `status` | Status badge (`Completed` or `In Progress`) |
| 6 | `Execution Time` | `totalDurationMs` | Human-readable duration (`ms`, `s`, or `m s`) |
| 7 | `Commands Executed` | `commandCount` | Formatted integer |
| 8 | `Last Execution` | `lastExecution` | Formatted local timestamp |
