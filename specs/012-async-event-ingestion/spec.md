# Feature Specification: Async Event Ingestion

**Feature Branch**: `012-async-event-ingestion`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "Update the POST : /api/v1/events API to async. Receive the Request, Validate the Request ( use the existing validations) and then return success response imeedietly and ingest the data to the EventStore in Background. this will increase the API Perfomance"

## Clarifications

### Session 2026-12-14

- Q: How should `POST /api/v1/events` behave if the background ingestion queue becomes completely full during an extreme traffic spike? → A: Reject excess requests synchronously with `503 Service Unavailable` and a standardized error payload (`errorCode`, `errorMessage`).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Immediate Asynchronous Acceptance of Valid Events (Priority: P1)

An external application or service submits a valid operational event to `POST /api/v1/events`. The service receives the request, runs all existing input validations synchronously, immediately returns a `202 Accepted` acknowledgement (`eventId`, `traceId`, `status`, `recordedAt`), and hands off the event for background ingestion into the event store so the caller is not blocked by storage latency.

**Why this priority**: Decoupling the HTTP response from event store write latency is the core purpose of this change, directly improving API responsiveness and throughput for callers.

**Independent Test**: Can be fully tested by submitting a valid event payload to `POST /api/v1/events` (including when event store persistence is artificially delayed) and verifying that `202 Accepted` with `eventId`, `traceId`, `status`, and `recordedAt` returns immediately while the event subsequently appears in the event store.

**Acceptance Scenarios**:

1. **Given** the service is running, **When** a client sends a valid JSON payload to `POST /api/v1/events`, **Then** the service validates the payload, immediately returns `202 Accepted` with `eventId`, `traceId`, `status`, and `recordedAt`, and persists the event to the event store asynchronously in the background.
2. **Given** the event store is experiencing elevated write latency, **When** a client sends a valid JSON payload to `POST /api/v1/events`, **Then** the `202 Accepted` response is still returned promptly without waiting for the slow event store write to finish.

---

### User Story 2 - Synchronous Validation Rejection for Invalid Payloads (Priority: P1)

An API client submits a malformed JSON request, a payload missing required fields, or a payload violating existing field constraints (such as invalid `severity` or negative `durationMs`) to `POST /api/v1/events`. The service validates the request synchronously and immediately rejects it with `400 Bad Request` and the standardized error payload (`errorCode`, `errorMessage`), without scheduling any background ingestion.

**Why this priority**: Preserving synchronous validation ensures callers receive immediate, deterministic feedback on bad input and prevents invalid data from entering the background ingestion pipeline.

**Independent Test**: Can be fully tested by sending invalid payloads (missing required fields, invalid `severity`, negative `durationMs`, or malformed JSON) to `POST /api/v1/events` and verifying `400 Bad Request` responses with `errorCode` and `errorMessage` and confirming no invalid event is ingested in the background.

**Acceptance Scenarios**:

1. **Given** a client sends a payload missing a required field (`eventType`, `sourceService`, or `severity`) or containing an invalid field value, **When** `POST /api/v1/events` is invoked, **Then** the service returns `400 Bad Request` synchronously with `errorCode` and `errorMessage` and does not trigger background ingestion.
2. **Given** a client sends syntactically malformed JSON, **When** `POST /api/v1/events` is invoked, **Then** the service returns `400 Bad Request` synchronously with `errorCode` and `errorMessage` and does not trigger background ingestion.

---

### User Story 3 - Background Ingestion Observability and Failure Isolation (Priority: P2)

A site reliability engineer or operator monitors the service while events are ingested asynchronously. Background ingestion operations preserve trace correlation (`traceId` and `spanId`) from the originating request, record ingestion and latency metrics, and isolate any background persistence failures so they are logged and metered without affecting API availability or already-acknowledged callers.

**Why this priority**: Asynchronous processing must not create observability blind spots or allow background storage errors to destabilize the API.

**Independent Test**: Can be fully tested by submitting valid events, inspecting structured logs and metrics to confirm trace correlation and accurate metric counts, and simulating a background event store failure to verify the error is logged and counted without failing the `POST /api/v1/events` response.

**Acceptance Scenarios**:

1. **Given** a valid event is accepted by `POST /api/v1/events`, **When** background ingestion executes, **Then** structured logs and traces emitted during background processing carry the originating `traceId` and update ingestion/processing metrics.
2. **Given** the event store fails during background persistence of an accepted event, **When** the failure occurs, **Then** the background task logs the error with trace correlation and records an error metric without crashing or blocking subsequent `POST /api/v1/events` requests.

---

### Edge Cases

- What happens when `GET /api/v1/events/{eventId}` or `GET /api/v1/events/summary` is called immediately after `POST /api/v1/events` returns `202 Accepted`? Because ingestion is asynchronous, the event becomes visible in queries and summaries once background persistence completes (eventual consistency).
- What happens when a burst of concurrent `POST /api/v1/events` requests arrives simultaneously? All valid requests are validated and acknowledged promptly, and background ingestion processes queued events safely without race conditions or lost updates.
- What happens when the event store is temporarily unavailable or timing out? `POST /api/v1/events` continues to validate and return `202 Accepted` immediately; background ingestion isolates the failure, logs it with trace context, and increments error metrics.
- What happens if the service receives a shutdown signal while background ingestion tasks are still in progress? The service allows in-flight background ingestion tasks a bounded grace period to finish persisting before shutting down.
- What happens when the bounded background ingestion queue reaches capacity during an extreme traffic spike? Excess requests are rejected synchronously with `503 Service Unavailable` and a standardized `errorCode` and `errorMessage` rather than blocking HTTP threads or growing memory unboundedly.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: `POST /api/v1/events` MUST synchronously validate incoming requests using all existing validation rules (required non-blank `eventType` and `sourceService`, valid `severity` of `INFO`, `WARN`, or `ERROR`, non-negative `durationMs` if provided, and valid JSON structure) before accepting the request.
- **FR-002**: System MUST synchronously reject invalid requests with `400 Bad Request` and a standardized JSON payload containing `errorCode` and `errorMessage`, without scheduling background ingestion.
- **FR-003**: Upon passing synchronous validation, `POST /api/v1/events` MUST immediately return `202 Accepted` with `eventId`, `traceId`, `status`, and `recordedAt` without waiting for event store persistence to complete.
- **FR-004**: System MUST ingest and persist each validated event into the event store asynchronously in the background using the generated `eventId`, `traceId`, and `recordedAt` values returned in the acknowledgement.
- **FR-005**: Background ingestion MUST preserve and propagate distributed trace context (`traceId`, `spanId`) from the originating HTTP request so all background logs and spans correlate with the request.
- **FR-006**: System MUST record custom latency timers and tagged success/error counters (including `errorCode` tags on errors) accurately across both synchronous request handling and asynchronous background ingestion.
- **FR-007**: Background event store failures MUST be isolated, logged with trace correlation, and recorded in error metrics without degrading `POST /api/v1/events` availability or propagating unhandled exceptions.
- **FR-008**: Concurrent asynchronous ingestion MUST be thread-safe and preserve data integrity in the event store under concurrent load.
- **FR-009**: When the bounded background ingestion queue is full, `POST /api/v1/events` MUST reject excess requests synchronously with `503 Service Unavailable` and a standardized JSON payload containing `errorCode` and `errorMessage`, while recording the error in metrics.

### Key Entities

- **TelemetryEvent**: Represents an accepted operational event with `eventId`, `eventType`, `sourceService`, `severity` (`INFO` | `WARN` | `ERROR`), optional `durationMs`, optional `metadata` map, `traceId`, and `recordedAt` timestamp.
- **EventIngestionResponse**: Represents the immediate `202 Accepted` acknowledgement returned to callers containing `eventId`, `traceId`, `status`, and `recordedAt`.
- **ErrorResponse**: Represents the standardized synchronous validation error payload containing `errorCode` and `errorMessage`.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: `POST /api/v1/events` response time for valid requests is decoupled from event store persistence latency, returning `202 Accepted` in under 50 ms at the 95th percentile under normal load even when event store writes are slower.
- **SC-002**: 100% of invalid payloads are rejected synchronously with `400 Bad Request` and standardized error details before any background ingestion is triggered.
- **SC-003**: 100% of accepted valid events are persisted to the event store in the background when the store is healthy, with no lost events under concurrent load.
- **SC-004**: 100% of background ingestion executions and failures emit trace-correlated structured logs (`traceId`, `spanId`) and update corresponding observability metrics.
- **SC-005**: Event store slowdowns or transient failures do not block `POST /api/v1/events` responses for valid requests within configured queue capacity, while overload beyond queue capacity fails fast with a standardized `503 Service Unavailable` response.

## Assumptions

- Callers of `POST /api/v1/events` already expect `202 Accepted` asynchronous semantics, so returning immediately after validation aligns with the existing HTTP contract and implies eventual consistency for subsequent read queries.
- Existing request/response JSON schemas, validation constraints, and standardized error codes remain unchanged.
- Background ingestion runs in-process without introducing an external message broker; if background persistence fails after acceptance, the failure is logged and metered rather than retried indefinitely or persisted to a separate dead-letter store.
- Existing documentation in `README.md` and `docs/` will be updated during implementation if operational behavior or configuration changes, per project governance.
