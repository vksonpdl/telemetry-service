# Data Model: Event Store Persistence & Retrieval

**Feature**: `002-event-retrieval-api` | **Date**: 2026-12-10

## Entities

### 1. `TelemetryEvent` (Existing — Persisted & Exposed)

Immutable domain representation of an ingested application event (`com.example.telemetry.model.TelemetryEvent`), now retained in `InMemoryEventStore` and serialized directly as JSON by the retrieval endpoints.

| Field | Type | Constraints | Description |
|-------|------|-------------|-------------|
| `eventId` | `String` | Non-null, UUID v4 | Unique server-generated identifier |
| `eventType` | `String` | Non-blank | Event category / type (used for exact-match filtering) |
| `sourceService` | `String` | Non-blank | Name of the emitting service |
| `severity` | `Severity` | Non-null (`INFO`, `WARN`, `ERROR`) | Event severity level |
| `durationMs` | `Long` | Optional, `>= 0` | Optional operation duration in milliseconds |
| `metadata` | `Map<String, Object>` | Non-null (empty map if omitted) | Arbitrary key-value payload (e.g., `message`, custom attributes) |
| `traceId` | `String` | Non-null | OpenTelemetry trace ID (or `"no-trace"` fallback) |
| `recordedAt` | `Instant` | Non-null, ISO-8601 UTC | Server ingestion timestamp |

### 2. `InMemoryEventStore` (Enhanced)

Thread-safe in-memory store (`com.example.telemetry.store.InMemoryEventStore`) maintaining:
- **Existing aggregations**: `totalEvents` (`LongAdder`) and `countsByTypeAndSeverity` (`ConcurrentHashMap<String, ConcurrentHashMap<Severity, LongAdder>>`).
- **New persisted event storage**:
  - `events` (`ConcurrentLinkedDeque<TelemetryEvent>`): Retains every validated `TelemetryEvent` in chronological ingestion order without a fixed capacity cap.
  - `eventsById` (`ConcurrentHashMap<String, TelemetryEvent>`): Indexes each `TelemetryEvent` by `eventId` for O(1) single-event lookup.

**Consistency & Thread-Safety Rules**:
- `record(TelemetryEvent)` appends to `events`, puts into `eventsById`, and updates `totalEvents` and `countsByTypeAndSeverity`.
- `getAllEvents()` returns an immutable `List<TelemetryEvent>` snapshot in chronological order.
- `getEventsByType(String eventType)` returns an immutable `List<TelemetryEvent>` snapshot matching `eventType` (exact string match) in chronological order.
- `findById(String eventId)` returns `Optional<TelemetryEvent>` from `eventsById`.

### 3. `ErrorResponse` (Existing — Reused for 400 / 404)

Standardized error payload (`com.example.telemetry.model.ErrorResponse`):
- `errorCode`: `String` (`"VALIDATION_ERROR"` for blank `eventType` filter; `"EVENT_NOT_FOUND"` for missing `eventId`)
- `errorMessage`: `String` (human-readable error description)
