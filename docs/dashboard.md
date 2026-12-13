# Telemetry Observability Dashboard (`GET /`)

[← Back to README](../README.md)

`telemetry-service` serves a zero-dependency Single Page Application directly from [src/main/resources/static/index.html](../src/main/resources/static/index.html) at `http://localhost:8080/`:

- **Global Controls**: Sticky header with live connection status badge, time-period selector (`1 Hour`, `1 Day` default, `10 Days`, `30 Days`, `All Time`), `Last Updated` timestamp, Light/Dark mode toggle (defaulting to Light Mode and persisted locally in `localStorage`), and manual `Reload` button.
- **Combined Summary Row**: On desktop viewports (`> 1024px`), **Top 5 Active Users** (20% width) and **Feature Execution Summary** (80% width) render side-by-side in a single row, stacking vertically on narrower viewports (`<= 1024px`). Each major section header (**Top 5 Active Users**, **Feature Execution Summary**, and **Error Event Log**) includes a minimal theme-adaptive icon.
- **Top 5 Active Users**: Horizontal bar leaderboard grouped by `metadata.user` (falling back to `"Anonymous / Unknown"` when missing/blank).
- **Feature Execution Summary**: Paginated (`5` rows/page) numbered table grouping events by `metadata.feature` (falling back to `"Unspecified"` when missing/blank) ordered by latest `recordedAt` descending, listing distinct `Users`, distinct `Agents`, derived `Status` (`Completed` when the latest event is `SPECKIT_IMPLEMENT` with `INFO` severity, otherwise `In Progress`), total `Execution Time`, `Commands Executed` count, and `Last Execution` timestamp.
- **Error Event Log**: Paginated (`5` rows/page) table of `ERROR`-severity events ordered newest first, with expandable error detail modal and `Previous`/`Next` controls.

## Related Documentation

- [REST API Reference](api-reference.md) — `GET /api/v1/events?view=dashboard` query parameters and response contract
- [Setup & Testing](setup-and-testing.md) — Running the service locally
