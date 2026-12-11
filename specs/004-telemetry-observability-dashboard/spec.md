# Feature Specification: Telemetry Observability Single Page Dashboard

**Feature Branch**: `004-telemetry-observability-dashboard`  
**Created**: 2026-12-11  
**Status**: Draft  
**Input**: Fetch GitHub issue https://github.com/vksonpdl/telemetry-service/issues/2 (including all comments and labels) and generate the feature specification for the Telemetry Observability Single Page Dashboard and its supporting event query optimizations.

## Problem Statement

While metrics scraping and time-series dashboards provide high-level counts and trends, engineers and team leads lack a dedicated, user-friendly interface to inspect rich, granular telemetry payloads—such as specific user activity, detailed error messages, repository/feature context, and operation execution durations.

Furthermore, fetching unbounded raw event logs and performing heavy filtering, grouping, and sorting strictly on the client side degrades responsiveness as event volume grows.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Global Dashboard Controls & Time-Window Filtering (Priority: P1)

As an engineering lead or developer, I want a unified header bar with a global **Time Period Selector** and a **Manual Refresh Button** so that all charts and tables on the dashboard update synchronously to reflect telemetry within my chosen timeframe.

**Why this priority**: Establishes the core interactive loop and data-fetching state management for the entire Single Page Application.

**Independent Test**: Load the dashboard, switch the period dropdown between `1 Hour`, `1 Day`, `10 Days`, and `30 Days`, and click the Refresh button; verify that a single coordinated data fetch is triggered and all three dashboard widgets update with matching timeframe data.

**Acceptance Scenarios**:

1. **Given** the dashboard is loaded, **When** the user views the initial state or selects a period from the global dropdown (`1 Hour`, `1 Day`, `10 Days`, `30 Days` — defaulting to `1 Day`), **Then** the dashboard fetches telemetry filtered to that exact rolling window and re-renders all widgets.
2. **Given** the dashboard is displaying data, **When** the user clicks the **Reload / Refresh** button, **Then** a subtle loading indicator appears while fresh data is retrieved, updating the "Last Updated" timestamp upon completion.
3. **Given** the dashboard header is visible, **When** the user views the page, **Then** it displays the service title ("Spec Kit Telemetry Observability"), a live connection status indicator, the global time period selector, the "Last Updated" timestamp, and the Reload button.

---

### User Story 2 - Top 5 Active Contributors Visualization (Priority: P1)

As a platform lead, I want to see the **Top 5 Most Active Users** ranked by total event count within the selected time period so I can understand developer adoption and engagement.

**Why this priority**: Provides immediate visibility into team adoption across repositories.

**Independent Test**: Ingest events for 7 distinct `metadata.user` values with varying counts; verify the widget displays only the top 5 users sorted in descending order by event count.

**Acceptance Scenarios**:

1. **Given** events exist within the selected time period, **When** the widget renders, **Then** events are grouped by `metadata.user` (falling back to `"Anonymous / Unknown"` if null or missing), sorted descending by count, and capped at the top 5 users.
2. **Given** the Top 5 Users widget renders, **When** viewed on desktop or mobile, **Then** it displays a horizontal bar visualization or ranked leaderboard showing each user's identifier and exact event count with proportional visual bars.

---

### User Story 3 - Paginated Error Event Log (Priority: P1)

As a developer troubleshooting Spec Kit hooks or agent failures, I want a dedicated, paginated table of all `ERROR`-severity events within the selected period so I can inspect failure reasons and contextual metadata without scrolling through healthy info logs.

**Why this priority**: Critical for rapid debugging of broken hooks, script timeouts, and agent integration errors across teams.

**Independent Test**: Ingest 12 events with `severity = "ERROR"` and 20 with `severity = "INFO"`; verify only the 12 error events appear, sorted newest-first, paginated at 5 rows per page with working Previous/Next controls.

**Acceptance Scenarios**:

1. **Given** telemetry events exist in the selected period, **When** the **Error Event Log** section loads, **Then** only events where `severity` equals `"ERROR"` are displayed, ordered by `recordedAt` descending.
2. **Given** more than 5 error events match the period, **When** viewing the table, **Then** pagination controls (`Page X of Y`, `Previous`, `Next`) restrict the view to **5 items per page**.
3. **Given** an error row is displayed, **When** inspecting the table columns, **Then** the user can clearly read `recordedAt`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`, and `metadata.error` (with truncation and an expandable detail view/popover for long error messages or stack traces).

---

### User Story 4 - Top 5 Slowest Operations (Latency Bottlenecks) (Priority: P2)

As a platform engineer, I want to view the **Top 5 Longest-Running Operations** ranked by `durationMs` so I can identify slow hooks, hanging scripts, or performance bottlenecks across repositories and runtimes.

**Why this priority**: Helps detect performance degradation (such as slow hook or script execution) before it causes agent timeouts.

**Independent Test**: Ingest events with varying `durationMs` values (including null/missing values); verify the table displays the top 5 events with the highest `durationMs` in descending order.

**Acceptance Scenarios**:

1. **Given** events with numeric `durationMs` values exist in the selected period, **When** the **Slowest Operations** table renders, **Then** the top 5 events with the highest `durationMs` are displayed in descending order, excluding events without a numeric `durationMs`.
2. **Given** a row in the Slowest Operations table, **When** inspecting the columns, **Then** it displays `durationMs` (formatted cleanly, e.g., `1,420 ms` or `1.42 s`), `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, and `metadata.repo`.

---

### Edge Cases

- **Empty State**: If zero events (or zero errors, or zero events with `durationMs`) exist for the selected period (e.g., `1 Hour`), widgets must display clean, informative empty-state messages (e.g., *"No errors recorded in the last 1 hour"*) rather than broken charts or blank tables.
- **Missing Nested Metadata Fields**: Events missing optional `metadata` properties (`user`, `runtime`, `feature`, `agent`, `repo`, `error`) or `durationMs` must gracefully render a subtle placeholder (`—`) without throwing client-side runtime errors.
- **API Unreachable or Error Response**: If the telemetry retrieval request fails, times out, or returns an error payload, a non-intrusive dismissible alert banner must appear at the top of the dashboard with a retry action while preserving any previously loaded view if available, and updating the header status indicator accordingly.
- **Invalid Query Parameters**: If an unsupported time period or invalid pagination parameter is supplied to the retrieval endpoint, the service must reject the request with a standardized JSON error payload containing `errorCode` and `errorMessage`.
- **Responsive Layout**: On desktop viewports, Top 5 Active Users (40% width) and Top 5 Slowest Operations (60% width) sit side-by-side above the full-width Error Event Log; on smaller viewports, cards stack cleanly without horizontal overflow breaking the page layout.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001 (Time-Window Filtering)**: The event retrieval capability (`GET /api/v1/events`) MUST support an optional `period` query parameter accepting `1h`, `1d`, `10d`, and `30d` (or an ISO-8601 `since` timestamp) to filter records server-side by `recordedAt`.
- **FR-002 (Dashboard Aggregated View)**: The event retrieval capability (`GET /api/v1/events`) MUST support a dashboard view mode (e.g., `?view=dashboard` with optional `period` and `page` parameters) that returns pre-computed dashboard slices in a single round-trip:
  1. `topUsers`: Top 5 `{ user, count }` entries grouped by `metadata.user` (mapping missing/null users to `"Anonymous / Unknown"`) within the selected period, sorted descending by count.
  2. `slowestEvents`: Top 5 event payloads with numeric `durationMs` ordered by `durationMs` descending within the selected period.
  3. `errors`: A paginated slice (`page`, fixed/default `size=5`) of events where `severity = "ERROR"` ordered by `recordedAt` descending, including `totalElements` and `totalPages` pagination metadata.
- **FR-003 (Backward Compatibility)**: Calling `GET /api/v1/events` with no query parameters MUST continue returning the existing standard event list contract so existing API consumers and scripts remain unbroken.
- **FR-004 (Query Efficiency)**: Event storage MUST support efficient server-side filtering, sorting, and grouping across `recordedAt`, `severity`, `durationMs`, and `metadata.user` so dashboard refreshes avoid full dataset scans as event volume scales.
- **FR-005 (Same-Origin Dashboard Hosting)**: The service MUST serve the Single Page Application directly from the service root (`/`) so the dashboard UI and telemetry API share the same origin without cross-origin configuration friction.
- **FR-006 (Global Controls & Refresh)**: The dashboard UI MUST provide a sticky header bar with the service title, connection status indicator, global time period selector (`1 Hour`, `1 Day` default, `10 Days`, `30 Days`), "Last Updated" timestamp, and manual Reload button with loading state feedback.
- **FR-007 (Error Log Inspection & Pagination)**: The Error Event Log widget MUST display all 10 required fields (`recordedAt`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`, `metadata.error`), support truncation with an expandable view for long error messages, and paginate at 5 items per page with `Page X of Y`, `Previous`, and `Next` controls.
- **FR-008 (Slowest Operations Inspection)**: The Slowest Operations widget MUST display the top 5 operations ranked by `durationMs` descending, presenting formatted `durationMs`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, and `metadata.repo`.
- **FR-009 (Standardized Error Contracts & Observability)**: Any error responses from the enhanced retrieval endpoint MUST return a standardized JSON payload containing `errorCode` and `errorMessage`, and all endpoint invocations MUST remain covered by structured trace-correlated logging, latency timers, and outcome counters without telemetry failures degrading API responses.
- **FR-010 (Documentation Synchronization)**: The root `README.md` MUST be updated to document the new dashboard UI route (`/`), updated `GET /api/v1/events` query parameters, and any configuration or operational details introduced by this feature.

### Key Entities *(include if feature involves data)*

- **Telemetry Event**: An immutable recorded event with `eventId`, `eventType`, `sourceService`, `severity`, `recordedAt`, optional `durationMs`, and nested `metadata` (`user`, `runtime`, `feature`, `agent`, `repo`, `error`).
- **Dashboard Summary**: A server-computed response projection for a given time window containing `topUsers` (ranked user-count pairs), `slowestEvents` (top 5 events by duration), and `errors` (paginated error event slice with `totalElements` and `totalPages`).
- **Time Window (`period`)**: A rolling lookback interval (`1h`, `1d`, `10d`, `30d`) evaluated relative to the current server timestamp against `recordedAt`.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Selecting any time period (`1 Hour`, `1 Day`, `10 Days`, `30 Days`) or clicking **Reload** updates all three dashboard sections in under `300ms` for datasets up to 50,000 events.
- **SC-002**: The **Top 5 Active Users** visualization accurately reflects grouped event counts for the selected period, maps missing or null `metadata.user` values to `"Anonymous / Unknown"`, and caps output at 5 entries.
- **SC-003**: The **Error Event Log** displays all 10 required fields (`recordedAt`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`, `metadata.error`) with working 5-item pagination and expandable error details.
- **SC-004**: The **Slowest Operations** table accurately ranks the top 5 highest numeric `durationMs` events in descending order with all 9 required duration, event, and metadata fields clearly readable.
- **SC-005**: Existing callers of `GET /api/v1/events` without query parameters receive identical behavior and response structure with zero regressions.

## Assumptions

- Existing event ingestion (`POST /api/v1/events`) and baseline retrieval (`GET /api/v1/events`) contracts from prior features remain in place and are extended rather than replaced.
- No user authentication or role-based access control is required for the dashboard in this iteration; the dashboard operates as an internal engineering observability view.
- Time-window filtering uses rolling lookback durations from the current server time (e.g., `1d` = last 24 hours) rather than calendar-day boundaries.
- Pagination in the Error Event Log resets to page 1 whenever the global time period changes.
