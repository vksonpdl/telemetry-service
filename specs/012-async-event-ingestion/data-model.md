# Data Model: Async Event Ingestion

**Feature**: `012-async-event-ingestion` | **Date**: 2026-12-14

## Entities

No database schema or JSON payload fields are added or removed. The existing entities are reused with clarified lifecycle timing for asynchronous persistence.

### 1. EventIngestionRequest (Inbound HTTP Payload)

Validated **synchronously** on `POST /api/v1/events` before background scheduling:

| Field | Type | Constraints |
|-------|------|-------------|
| `eventType` | `String` | Required, non-blank |
| `sourceService` | `String` | Required, non-blank |
| `severity` | `Severity` (`INFO`, `WARN`, `ERROR`) | Required, must match allowed enum values |
| `durationMs` | `Long` | Optional, must be `>= 0` when provided |
| `metadata` | `Map<String, Object>` | Optional; defaults to empty immutable map |

### 2. EventIngestionResponse (Immediate `202 Accepted` Payload)

Returned **synchronously** immediately after validation and background task submission:

| Field | Type | Value / Source |
|-------|------|----------------|
| `eventId` | `String` (UUID) | Generated synchronously prior to background submission |
| `traceId` | `String` | Resolved from active HTTP trace context (`"no-trace"` fallback) |
| `status` | `String` | `"ACCEPTED"` |
| `recordedAt` | `Instant` | Captured synchronously (`Instant.now()`) prior to background submission |

### 3. TelemetryEvent (Persisted Domain Entity)

Constructed **synchronously** as an immutable snapshot and passed to the background worker for `EventStore.record(event)`:

| Field | Type | Notes |
|-------|------|-------|
| `eventId` | `String` | Matches `EventIngestionResponse.eventId` |
| `eventType` | `String` | Validated inbound `eventType` |
| `sourceService` | `String` | Validated inbound `sourceService` |
| `severity` | `Severity` | Validated inbound `severity` |
| `durationMs` | `Long` | Optional; nullable |
| `metadata` | `Map<String, Object>` | Unmodifiable defensive copy |
| `traceId` | `String` | Correlated HTTP request `traceId` |
| `recordedAt` | `Instant` | Matches `EventIngestionResponse.recordedAt` |

### 4. ErrorResponse (Synchronous Validation & Overload Error Payload)

Returned **synchronously** via `GlobalExceptionHandler`:
- `400 Bad Request` on validation/JSON errors (`VALIDATION_ERROR`, `INVALID_JSON`, etc.)
- `503 Service Unavailable` when the bounded background ingestion queue is full (`QUEUE_FULL`)

| Field | Type | Notes |
|-------|------|-------|
| `errorCode` | `String` | Standardized error code (e.g., `VALIDATION_ERROR`, `INVALID_JSON`, `QUEUE_FULL`) |
| `errorMessage` | `String` | Human-readable error detail |

## Lifecycle State Transitions

```text
HTTP POST /api/v1/events
   │
   ├─► [Sync Validation Fails] ──► 400 Bad Request (ErrorResponse) [No background task]
   │
   └─► [Sync Validation Passes]
          │
          ├──► Generate eventId, traceId, recordedAt, immutable TelemetryEvent
          ├──► Submit background ingestion task (with propagated Trace/MDC context)
          │       │
          │       ├─► [Queue Full / Rejected] ──► 503 Service Unavailable (ErrorResponse: QUEUE_FULL)
          │       │
          │       └─► [Queued] ──► Return 202 Accepted (EventIngestionResponse) immediately
          │                            │
          │                            ▼ (Background Worker Thread)
          │                      [Open custom span "telemetry.event.ingest"]
          │                            │
          │                            ├─► EventStore.record(event) succeeds
          │                            │      └──► Increment telemetry_events_ingested_total
          │                            │
          │                            └─► EventStore.record(event) throws RuntimeException
          │                                   └──► Log error (with traceId/spanId) + Increment telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}
          │                            │
          │                            ▼ (finally)
          │                      [End custom span + Record telemetry_event_processing_duration]
```
