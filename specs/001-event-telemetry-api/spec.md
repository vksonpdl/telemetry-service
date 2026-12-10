# Feature Specification: Event Telemetry Service API

**Feature Branch**: `001-event-telemetry-api`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "Build a standalone telemetry-service REST API that ingests application events and demonstrates end-to-end OpenTelemetry tracing and Micrometer metrics. Core Capabilities: 1. POST /api/v1/events: Accepts a JSON event payload (eventType, sourceService, severity, optional durationMs, and optional metadata map), validates the input, processes it inside a custom OpenTelemetry span, and returns 202 Accepted with eventId, traceId, status, and recordedAt. 2. GET /api/v1/events/summary: Returns an aggregated JSON summary of ingested events grouped by eventType and severity from an in-memory thread-safe store. 3. Custom Metrics: Record a Micrometer counter (telemetry_events_ingested_total tagged by eventType, sourceService, severity), an error counter (telemetry_events_errors_total tagged by errorCode), and a timer (telemetry_event_processing_duration) for event processing. 4. Observability Endpoints: Expose Actuator health, metrics, and Prometheus scrape endpoints (/actuator/health, /actuator/metrics, /actuator/prometheus) and configure OTLP trace/metric export via environment variables. 5. Error Handling: Return 400 Bad Request with standardized errorCode and errorMessage for missing required fields, invalid severity values (allowed: INFO, WARN, ERROR), or malformed JSON."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ingest Application Events with Distributed Trace Correlation (Priority: P1)

An external application or service submits an operational event (such as a login, payment, or error event) to `POST /api/v1/events` and receives an immediate acknowledgement containing a unique event identifier, the active distributed trace identifier, acceptance status, and recording timestamp, while the service records the event in thread-safe memory and traces the processing inside a custom span.

**Why this priority**: Event ingestion is the primary entry point and core value of the service; without it, no summaries, metrics, or end-to-end traces can be produced.

**Independent Test**: Can be fully tested by sending a valid JSON event payload to `POST /api/v1/events` and verifying a `202 Accepted` JSON response containing `eventId`, `traceId`, `status`, and `recordedAt`, along with structured logs containing `traceId` and `spanId`.

**Acceptance Scenarios**:

1. **Given** the service is running, **When** a client sends a valid JSON payload to `POST /api/v1/events` with `eventType`, `sourceService`, `severity` (`INFO`, `WARN`, or `ERROR`), and optional `durationMs` and `metadata` map, **Then** the service processes the event inside a custom span, stores it in the thread-safe in-memory store, and returns `202 Accepted` with `eventId`, `traceId`, `status`, and `recordedAt`.
2. **Given** a client omits optional fields (`durationMs` and `metadata`), **When** the client sends a valid payload with only `eventType`, `sourceService`, and `severity`, **Then** the service accepts the event and returns `202 Accepted` with the complete acknowledgement payload.

---

### User Story 2 - Reject Invalid Event Payloads with Standardized Errors (Priority: P1)

An API client submits a malformed JSON request, a payload missing required fields, or a payload with an unsupported severity value, and receives a predictable `400 Bad Request` JSON response with `errorCode` and `errorMessage` so the caller can diagnose and fix the integration issue.

**Why this priority**: Input validation and standardized error contracts are mandatory governance requirements and prevent corrupt data from entering the event store or metrics.

**Independent Test**: Can be fully tested by sending invalid payloads (missing `eventType`, invalid `severity`, or malformed JSON) to `POST /api/v1/events` and verifying `400 Bad Request` responses containing `errorCode` and `errorMessage`.

**Acceptance Scenarios**:

1. **Given** a client sends a payload missing a required field (`eventType`, `sourceService`, or `severity`), **When** `POST /api/v1/events` is invoked, **Then** the service returns `400 Bad Request` with a standardized JSON body containing `errorCode` and `errorMessage`.
2. **Given** a client sends a payload with a `severity` value other than `INFO`, `WARN`, or `ERROR`, **When** `POST /api/v1/events` is invoked, **Then** the service returns `400 Bad Request` with `errorCode` and `errorMessage`.
3. **Given** a client sends syntactically malformed JSON, **When** `POST /api/v1/events` is invoked, **Then** the service returns `400 Bad Request` with `errorCode` and `errorMessage`.

---

### User Story 3 - Query Aggregated Event Summary (Priority: P2)

An operator or monitoring dashboard queries `GET /api/v1/events/summary` to view an aggregated JSON summary of all ingested events grouped by `eventType` and `severity`, enabling quick visibility into event volume and severity distribution.

**Why this priority**: Aggregation provides immediate operational visibility over ingested events and validates thread-safe in-memory state management.

**Independent Test**: Can be fully tested by ingesting multiple events across different `eventType` and `severity` combinations (including concurrently) and verifying `GET /api/v1/events/summary` returns accurate grouped counts.

**Acceptance Scenarios**:

1. **Given** multiple events have been ingested across different `eventType` and `severity` values, **When** a client requests `GET /api/v1/events/summary`, **Then** the service returns `200 OK` with a JSON summary grouping event counts by `eventType` and `severity`.
2. **Given** no events have been ingested yet, **When** a client requests `GET /api/v1/events/summary`, **Then** the service returns `200 OK` with an empty summary representation and zero total count.

---

### User Story 4 - Observe Service Health, Custom Metrics, and OTLP Telemetry (Priority: P2)

A site reliability engineer or observability platform scrapes `/actuator/health`, `/actuator/metrics`, and `/actuator/prometheus`, inspects structured logs containing `traceId` and `spanId`, and configures OTLP trace and metric export via environment variables without telemetry export failures impacting API availability.

**Why this priority**: End-to-end observability and resilient telemetry isolation are non-negotiable architectural requirements of the service.

**Independent Test**: Can be fully tested by ingesting valid and invalid events, querying `/actuator/health`, `/actuator/metrics`, and `/actuator/prometheus` to verify custom counters and timers are exposed, checking logs for `traceId` and `spanId`, and verifying API requests still succeed when the OTLP endpoint is unreachable.

**Acceptance Scenarios**:

1. **Given** valid and invalid events have been processed, **When** `/actuator/prometheus` or `/actuator/metrics` is queried, **Then** the metrics `telemetry_events_ingested_total` (tagged by `eventType`, `sourceService`, `severity`), `telemetry_events_errors_total` (tagged by `errorCode`), and `telemetry_event_processing_duration` are present and reflect recorded operations.
2. **Given** the service is running with OTLP export configured via environment variables and the OTLP collector is unreachable, **When** clients call `POST /api/v1/events` or `GET /api/v1/events/summary`, **Then** all API responses continue to succeed normally without errors or blocking.
3. **Given** any HTTP request or service operation executes, **When** application logs are emitted, **Then** structured log entries include `traceId` and `spanId`.

---

### Edge Cases

- What happens when `POST /api/v1/events` receives concurrent requests for the same `eventType` and `severity`? The in-memory store updates counts atomically without lost updates or race conditions.
- What happens when `durationMs` is negative or non-numeric? Validation rejects the request with `400 Bad Request` and a standardized `errorCode` and `errorMessage`.
- What happens when `metadata` is omitted, empty, or contains multiple key-value entries? Omitted or empty `metadata` is accepted gracefully; provided entries are retained with the event.
- What happens when `GET /api/v1/events/summary` is called while events are actively being ingested? The summary reflects a consistent, thread-safe snapshot without throwing concurrency exceptions.
- What happens when the configured OTLP collector is down or times out? Trace and metric export failures are handled asynchronously/gracefully without failing or delaying API responses.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST expose `POST /api/v1/events` accepting `application/json` payloads containing required fields `eventType` (non-blank string), `sourceService` (non-blank string), and `severity` (allowed values: `INFO`, `WARN`, `ERROR`), plus optional `durationMs` (non-negative number) and `metadata` (key-value map).
- **FR-002**: System MUST process each valid event inside a custom OpenTelemetry span, persist the event in a thread-safe in-memory store, and return `202 Accepted` with a JSON payload containing `eventId`, `traceId`, `status`, and `recordedAt`.
- **FR-003**: System MUST expose `GET /api/v1/events/summary` returning `200 OK` with a JSON summary of ingested events grouped by `eventType` and `severity`.
- **FR-004**: System MUST return `400 Bad Request` with a standardized JSON payload containing `errorCode` and `errorMessage` for missing/blank required fields, invalid `severity` values, invalid field types/values (e.g., negative `durationMs`), or malformed JSON.
- **FR-005**: System MUST record a Micrometer counter named `telemetry_events_ingested_total` tagged by `eventType`, `sourceService`, and `severity` for each successfully ingested event.
- **FR-006**: System MUST record a Micrometer counter named `telemetry_events_errors_total` tagged by `errorCode` for each failed request or error outcome.
- **FR-007**: System MUST record a Micrometer timer named `telemetry_event_processing_duration` measuring event processing duration, and endpoints MUST record latency timers and tagged success/error counters.
- **FR-008**: System MUST expose `/actuator/health`, `/actuator/metrics`, and `/actuator/prometheus` endpoints for health checks and metrics scraping.
- **FR-009**: System MUST support configuring OTLP trace and metric export endpoints via environment variables and MUST isolate telemetry export failures so they never break or degrade API functionality.
- **FR-010**: System MUST emit structured logs containing `traceId` and `spanId` on every HTTP request and service operation.

### Key Entities

- **TelemetryEvent**: Represents an ingested application event with `eventId`, `eventType`, `sourceService`, `severity` (`INFO` | `WARN` | `ERROR`), optional `durationMs`, optional `metadata` map, `traceId`, and `recordedAt` timestamp.
- **EventIngestionResponse**: Represents the `202 Accepted` acknowledgement returned to callers containing `eventId`, `traceId`, `status`, and `recordedAt`.
- **EventSummary**: Represents the aggregated view of ingested events grouped by `eventType` and `severity`, along with total event count.
- **ErrorResponse**: Represents the standardized error payload containing `errorCode` and `errorMessage`.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of valid event submissions receive an acceptance acknowledgement containing a unique event identifier, trace correlation identifier, status, and timestamp.
- **SC-002**: 100% of invalid submissions (missing required fields, unsupported severity, malformed JSON) are rejected with a standardized error code and human-readable error message.
- **SC-003**: Aggregated event summary counts match 100% of successfully ingested events grouped by type and severity, including under concurrent request load.
- **SC-004**: Every processed request produces correlated trace identifiers in logs and updates corresponding ingestion, error, and latency metrics observable via health/metrics endpoints.
- **SC-005**: 100% of API endpoints remain functional and responsive even when external telemetry export destinations are unavailable or misconfigured.

## Assumptions

- Events are stored solely in memory for the lifetime of the service process; persistence across restarts is out of scope.
- No authentication or authorization is required for this standalone service in v1.
- `severity` matching expects exact enum values `INFO`, `WARN`, or `ERROR`.
- `durationMs`, when provided, must be zero or positive; negative values are treated as validation errors (`400 Bad Request`).
- `status` in the `202 Accepted` response defaults to `"ACCEPTED"`.
