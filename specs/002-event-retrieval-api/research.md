# Research: Event Store Persistence & Retrieval

**Feature**: `002-event-retrieval-api` | **Date**: 2026-12-10

## Decisions

### 1. Thread-Safe In-Memory Storage Structure
- **Decision**: Maintain both a `ConcurrentLinkedDeque<TelemetryEvent>` (for lock-free chronological insertion and iteration) and a `ConcurrentHashMap<String, TelemetryEvent>` (keyed by `eventId` for O(1) single-event lookup) inside `InMemoryEventStore`.
- **Rationale**: `ConcurrentLinkedDeque` preserves exact ingestion order without global locking under concurrent `POST /api/v1/events` writes, while `ConcurrentHashMap` avoids O(n) scans for `GET /api/v1/events/{eventId}`. Returning `List.copyOf(...)` / `Collections.unmodifiableList(...)` yields a safe immutable snapshot for callers.
- **Alternatives considered**:
  - `CopyOnWriteArrayList`: Poor write throughput under concurrent ingestion due to full-array copies on every `record()`.
  - `Collections.synchronizedList(new ArrayList<>())`: Coarse-grained lock blocks readers during writes and requires manual synchronization during iteration.
  - Single `ConcurrentHashMap` without order: Does not preserve deterministic chronological ordering.

### 2. Blank `eventType` Filter Validation
- **Decision**: Validate `eventType` when provided (non-null) in `EventController` / `EventIngestionService`: if `eventType != null && eventType.isBlank()`, throw an `IllegalArgumentException` (or dedicated `InvalidQueryParameterException`) handled by `GlobalExceptionHandler` to return HTTP `400 Bad Request` with `errorCode = "VALIDATION_ERROR"` and `errorMessage = "eventType filter must not be blank"`.
- **Rationale**: Reuses the existing `VALIDATION_ERROR` error code and `GlobalExceptionHandler` pipeline so `TelemetryMetricsRecorder.recordError("VALIDATION_ERROR")` and `recordEndpointOutcome` are recorded consistently.
- **Alternatives considered**:
  - Bean Validation `@NotBlank` on `@RequestParam`: In Spring Boot 3.x, method parameter validation throws `HandlerMethodValidationException` (not `MethodArgumentNotValidException`), requiring extra handler boilerplate for a single optional parameter.

### 3. Missing Event Handling for `GET /api/v1/events/{eventId}`
- **Decision**: Introduce `EventNotFoundException` (runtime exception) thrown when `eventId` is not present in `InMemoryEventStore`, mapped by `GlobalExceptionHandler` to HTTP `404 Not Found` with `errorCode = "EVENT_NOT_FOUND"` and a descriptive `errorMessage`.
- **Rationale**: Aligns with Constitution Principle II (standardized JSON `ErrorResponse` with `errorCode` and `errorMessage`) and Principle III (automatic error counter and endpoint outcome recording in `GlobalExceptionHandler`).
- **Alternatives considered**:
  - Returning `ResponseEntity.notFound().build()` (empty 404 body): Violates Constitution Principle II, which mandates `errorCode` and `errorMessage` on all error responses.

### 4. Endpoint Metric Tag Cardinality
- **Decision**: Record `TelemetryMetricsRecorder.recordEndpointOutcome(...)` using the route template constant `"/api/v1/events/{eventId}"` rather than the raw request URI containing the UUID.
- **Rationale**: Prevents unbounded Prometheus/Micrometer metric cardinality explosion from unique `eventId` values, while `GlobalExceptionHandler` can also normalize or use the matched pattern if needed.
- **Alternatives considered**:
  - Using `request.getRequestURI()` directly for `GET /api/v1/events/{eventId}`: Would create a new time series per `eventId` in Micrometer/Prometheus.
