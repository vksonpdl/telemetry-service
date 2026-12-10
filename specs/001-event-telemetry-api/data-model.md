# Data Model: Event Telemetry Service API

**Feature**: `001-event-telemetry-api` | **Date**: 2026-12-08

## Entities & DTOs

### 1. `Severity` (Enum)
Allowed event severity levels:
- `INFO`
- `WARN`
- `ERROR`

Validation: Any other string or null value is rejected with HTTP `400 Bad Request` (`errorCode: "INVALID_SEVERITY"` or `"VALIDATION_ERROR"`).

---

### 2. `EventIngestionRequest` (Inbound DTO)
| Field | Type | Required | Constraints |
|---|---|---|---|
| `eventType` | `String` | Yes | `@NotBlank` |
| `sourceService` | `String` | Yes | `@NotBlank` |
| `severity` | `Severity` | Yes | `@NotNull`; must be `INFO`, `WARN`, or `ERROR` |
| `durationMs` | `Long` | No | `@PositiveOrZero` (nullable; must be `>= 0` if provided) |
| `metadata` | `Map<String, Object>` | No | Optional key-value map (defaults to empty map if omitted) |

---

### 3. `TelemetryEvent` (Domain Model)
Represents an ingested and enriched event stored/processed by the service:
| Field | Type | Description |
|---|---|---|
| `eventId` | `String` (UUID) | Unique identifier generated upon ingestion |
| `eventType` | `String` | Event category/name |
| `sourceService` | `String` | Originating service identifier |
| `severity` | `Severity` | `INFO`, `WARN`, or `ERROR` |
| `durationMs` | `Long` | Optional operation duration in milliseconds |
| `metadata` | `Map<String, Object>` | Optional immutable copy of event metadata |
| `traceId` | `String` | Active OpenTelemetry trace ID (32-char hex or fallback `"no-trace"`) |
| `recordedAt` | `Instant` | UTC timestamp when the event was recorded |

---

### 4. `EventIngestionResponse` (Outbound DTO - `202 Accepted`)
| Field | Type | Description |
|---|---|---|
| `eventId` | `String` | Generated UUID of the ingested event |
| `traceId` | `String` | Active trace ID from OpenTelemetry/Micrometer span |
| `status` | `String` | Acceptance status (`"ACCEPTED"`) |
| `recordedAt` | `Instant` | ISO-8601 UTC timestamp |

---

### 5. `EventSummaryResponse` (Outbound DTO - `200 OK`)
| Field | Type | Description |
|---|---|---|
| `totalEvents` | `long` | Total count of all ingested events |
| `byEventType` | `Map<String, Map<Severity, Long>>` | Aggregated counts grouped by `eventType`, then `severity` |

When no events have been ingested, `totalEvents` is `0` and `byEventType` is `{}`.

---

### 6. `ErrorResponse` (Standardized Error DTO)
| Field | Type | Description |
|---|---|---|
| `errorCode` | `String` | Machine-readable error code (e.g., `VALIDATION_ERROR`, `INVALID_SEVERITY`, `MALFORMED_JSON`, `INTERNAL_ERROR`) |
| `errorMessage` | `String` | Human-readable explanation of the error |

---

## State & Concurrency Rules

- **In-Memory Store**: Thread-safe aggregation backed by `ConcurrentHashMap<String, ConcurrentHashMap<Severity, LongAdder>>` and a `LongAdder` for `totalEvents`.
- **Atomicity**: Each valid event increments `totalEvents` and the `(eventType, severity)` bucket atomically.
- **Snapshot Consistency**: `GET /api/v1/events/summary` reads each `LongAdder.sum()` into an immutable response snapshot without locking out concurrent writers.
