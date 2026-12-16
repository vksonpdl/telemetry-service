# Research: Async Event Ingestion

**Feature**: `012-async-event-ingestion` | **Date**: 2026-12-14

## 1. Asynchronous Execution & Spring Proxy Boundaries

- **Decision**: Configure a dedicated `ThreadPoolTaskExecutor` bean (`eventIngestionExecutor`) and submit background persistence tasks explicitly via the injected `Executor` (or a separate Spring-managed `@Async` component) rather than self-invoking an `@Async` method on `EventIngestionService`.
- **Rationale**: Self-invocation of `@Async` methods within the same bean bypasses Spring AOP proxies and runs synchronously on the HTTP thread. Using an injected `ThreadPoolTaskExecutor` (or dedicated collaborator bean) guarantees true asynchronous execution and makes unit testing straightforward (e.g., passing a synchronous or controllable `Executor` in unit tests and verifying async execution in integration tests).
- **Alternatives Considered**:
  - `@Async` on a private/same-class method in `EventIngestionService`: Rejected because Spring AOP proxies do not intercept self-invocations.
  - Reactor / WebFlux reactive stack: Rejected because the project uses Spring MVC (`spring-boot-starter-web`) and JDBC (`spring-boot-starter-jdbc`), and the constitution mandates the existing Spring Boot 3.x stack without unnecessary paradigm shifts.

## 2. Distributed Trace & MDC Context Propagation

- **Decision**: Attach a `TaskDecorator` (using Spring's `ContextPropagatingTaskDecorator` backed by Micrometer Context Propagation, or explicit `Tracer.currentSpan()` + MDC capture/restore) to `eventIngestionExecutor`.
- **Rationale**: Constitution Principle III requires every HTTP request and service operation to emit structured logs containing `traceId` and `spanId`. Without context propagation, background threads lose the HTTP request's trace/span context and log empty `traceId`/`spanId`. Propagating the observation/trace context before running the background task ensures the background span (`telemetry.event.ingest`) becomes a child span of the HTTP request span and all structured logs carry the correlated `traceId` and `spanId`.
- **Alternatives Considered**:
  - Passing `traceId` only as a string field on `TelemetryEvent`: Rejected because SLF4J MDC and OpenTelemetry child spans would not be active on the worker thread, breaking log correlation and span hierarchy.

## 3. Synchronous Validation & Immediate `202 Accepted` Flow

- **Decision**: Keep `@Valid @RequestBody EventIngestionRequest` and `GlobalExceptionHandler` completely synchronous in `EventController`. Inside `EventIngestionService.ingest(request)`:
  1. Resolve the active `traceId` from `Tracer` (with `"no-trace"` fallback).
  2. Generate `eventId` (UUID) and `recordedAt` (`Instant.now()`).
  3. Build the immutable `TelemetryEvent`.
  4. Submit the persistence + metrics task to `eventIngestionExecutor`.
  5. Immediately return `EventIngestionResponse(eventId, traceId, "ACCEPTED", recordedAt)`.
- **Rationale**: Guarantees `400 Bad Request` (`errorCode`, `errorMessage`) is returned synchronously for all invalid payloads before any background work is scheduled, while valid requests return `202 Accepted` immediately without waiting for `EventStore.record(event)`.
- **Alternatives Considered**:
  - Moving validation into the background worker: Rejected because callers would receive `202 Accepted` for invalid payloads, violating FR-002 and the existing API contract.

## 4. Background Error Handling, Queue Saturation & Graceful Shutdown

- **Decision**:
  - Wrap background execution in `try/catch (RuntimeException ex)` + `finally`:
    - On success: call `eventStore.record(event)` and `metricsRecorder.recordEventIngested(...)`.
    - On failure: log error with `eventId`, `eventType`, `sourceService`, and correlated `traceId`/`spanId`, and call `metricsRecorder.recordError("ASYNC_INGESTION_ERROR")` without rethrowing.
    - In `finally`: close the background span and record `telemetry_event_processing_duration`.
  - Configure `setWaitForTasksToCompleteOnShutdown(true)` and `setAwaitTerminationSeconds(10)` on `eventIngestionExecutor`.
  - Use `ThreadPoolExecutor.AbortPolicy` (the default) on the bounded queue (configurable, default `1000`): when saturated, `executor.execute(...)` throws `TaskRejectedException`, which is translated into a domain `IngestionQueueFullException` (or handled in `GlobalExceptionHandler`) returning `503 Service Unavailable` with `ErrorResponse(errorCode="QUEUE_FULL", errorMessage=...)` and recording `telemetry_events_errors_total` and endpoint error metrics.
- **Rationale**: Isolates storage failures from the HTTP caller, preserves full error observability via `telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}`, protects server memory and `POST /api/v1/events` p95 latency under extreme overload (`FR-009`), and drains in-flight tasks cleanly on shutdown.
- **Alternatives Considered**:
  - `CallerRunsPolicy` on queue saturation: Rejected per clarification decision (`FR-009`) because running persistence on the HTTP thread blocks callers and violates fast, predictable response latency under overload.
  - Unbounded queue / `DiscardPolicy`: Rejected because unbounded queues risk OOM under sustained outages and `DiscardPolicy` silently drops accepted events.
