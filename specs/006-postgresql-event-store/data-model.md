# Data Model: PostgreSQL Event Store

**Feature**: `006-postgresql-event-store`  
**Date**: 2026-12-12

## 1. Relational Schema (`telemetry_events`)

Managed idempotently via Flyway (`src/main/resources/db/migration/V1__create_telemetry_events_table.sql`).

| Column | PostgreSQL Type | Nullable | Constraints / Default | Notes |
|--------|----------------|----------|-----------------------|-------|
| `event_id` | `VARCHAR(64)` | NO | `PRIMARY KEY` | Server-generated UUID string |
| `event_type` | `VARCHAR(255)` | NO | | Event category (e.g., `USER_LOGIN`) |
| `source_service` | `VARCHAR(255)` | NO | | Originating service name |
| `severity` | `VARCHAR(16)` | NO | `CHECK (severity IN ('INFO', 'WARN', 'ERROR'))` | Maps to `Severity` enum |
| `duration_ms` | `BIGINT` | YES | `CHECK (duration_ms IS NULL OR duration_ms >= 0)` | Optional operation duration in ms |
| `metadata` | `JSONB` | NO | `DEFAULT '{}'::jsonb` | Arbitrary key-value attributes; `{}` when absent |
| `trace_id` | `VARCHAR(64)` | NO | | OpenTelemetry trace ID or `"no-trace"` |
| `recorded_at` | `TIMESTAMPTZ` | NO | | UTC timestamp (`Instant`) |

### Indexes

| Index Name | Definition | Purpose |
|------------|------------|---------|
| `pk_telemetry_events` | `PRIMARY KEY (event_id)` | O(1)/B-tree single-event lookup (`findById`) |
| `idx_telemetry_events_recorded_at` | `BTREE (recorded_at ASC)` | Chronological scans and `since` time-window filtering |
| `idx_telemetry_events_type_recorded_at` | `BTREE (event_type, recorded_at ASC)` | `eventType` + `since` filtered event retrieval |
| `idx_telemetry_events_severity_recorded_at` | `BTREE (severity, recorded_at DESC)` | Dashboard paginated `ERROR` events (`WHERE severity = 'ERROR' ORDER BY recorded_at DESC`) |
| `idx_telemetry_events_duration_ms_desc` | `BTREE (duration_ms DESC, recorded_at DESC) WHERE duration_ms IS NOT NULL` | Dashboard top-5 slowest operations |
| `idx_telemetry_events_metadata_gin` | `GIN (metadata)` | `JSONB` containment (`metadata @> ?::jsonb`) and metadata attribute queries |

## 2. Domain Model Mapping (`TelemetryEvent`)

`TelemetryEvent` (`com.example.telemetry.model.TelemetryEvent`) remains unchanged in structure:

- `eventId` ↔ `event_id`
- `eventType` ↔ `event_type`
- `sourceService` ↔ `source_service`
- `severity` ↔ `severity` (`Severity.valueOf(...)`)
- `durationMs` ↔ `duration_ms` (nullable `Long`)
- `metadata` ↔ `metadata` (`JSONB` serialized/deserialized via Jackson `ObjectMapper` as `Map<String, Object>`, immutable empty map when `{}`)
- `traceId` ↔ `trace_id`
- `recordedAt` ↔ `recorded_at` (`OffsetDateTime` / `Timestamp` ↔ `Instant`)

## 3. Store Interface Contract (`EventStore`)

`com.example.telemetry.store.EventStore`:

- `void record(TelemetryEvent event)`
- `List<TelemetryEvent> getAllEvents()`
- `List<TelemetryEvent> getEventsByType(String eventType)`
- `List<TelemetryEvent> getEventsSince(Instant since, String eventType)`
- `List<TelemetryEvent> getEventsSince(Instant since, String eventType, Map<String, String> metadataFilter)`
- `Optional<TelemetryEvent> findById(String eventId)`
- `long getTotalEvents()`
- `Map<String, Map<Severity, Long>> getSummarySnapshot()`
- `DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page)`

### Behavioral Rules

- **User Resolution in Dashboard**: `COALESCE(NULLIF(BTRIM(metadata->>'user'), ''), 'Anonymous / Unknown')`, ordered by `count DESC, resolved_user ASC`, limited to 5.
- **Slowest Events in Dashboard**: `duration_ms IS NOT NULL` within `since` window, ordered by `duration_ms DESC, recorded_at DESC`, limited to 5.
- **Error Pagination in Dashboard**: `severity = 'ERROR'` within `since` window, ordered by `recorded_at DESC`, page size `5`.
- **Metadata Containment Filter**: When `metadataFilter` is non-empty, filter rows matching `metadata @> :filterJson::jsonb` (using `GIN` index) in chronological order (`recorded_at ASC`).
