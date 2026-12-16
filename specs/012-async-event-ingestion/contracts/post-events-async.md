# Contract: `POST /api/v1/events` (Asynchronous Ingestion)

**Feature**: `012-async-event-ingestion` | **Date**: 2026-12-14

## Endpoint

`POST /api/v1/events`

- **Consumes**: `application/json`
- **Produces**: `application/json`

## Request Contract (Unchanged)

```json
{
  "eventType": "USER_LOGIN",
  "sourceService": "auth-service",
  "severity": "INFO",
  "durationMs": 42,
  "metadata": {
    "region": "us-east-1"
  }
}
```

## Response Contracts

### `202 Accepted` (Immediate Asynchronous Acknowledgement)

Returned immediately after synchronous validation passes and the background ingestion task is queued. Persistence to `EventStore` completes asynchronously.

```json
{
  "eventId": "550e8400-e29b-41d4-a716-446655440000",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "status": "ACCEPTED",
  "recordedAt": "2026-12-14T15:24:27.123456Z"
}
```

### `400 Bad Request` (Synchronous Validation Failure)

Returned synchronously for malformed JSON, missing/blank required fields, invalid `severity`, or negative `durationMs`. No background task is scheduled.

```json
{
  "errorCode": "VALIDATION_ERROR",
  "errorMessage": "eventType must not be blank"
}
```

### `503 Service Unavailable` (Queue Saturation Overload)

Returned synchronously when the bounded background ingestion queue is full. `telemetry_events_errors_total{errorCode="QUEUE_FULL"}` and endpoint error metrics are incremented.

```json
{
  "errorCode": "QUEUE_FULL",
  "errorMessage": "Event ingestion queue is full; please retry later"
}
```

## Behavioral & Observability Guarantees

1. **Non-blocking Response**: `POST /api/v1/events` does not wait for `EventStore.record(event)` to finish before returning `202 Accepted`.
2. **Eventual Consistency**: Immediately subsequent `GET /api/v1/events/{eventId}` or `GET /api/v1/events/summary` calls reflect the event once background persistence finishes.
3. **Trace Propagation**: Background ingestion runs under the originating request's `traceId` and emits correlated structured logs (`traceId`, `spanId`).
4. **Metrics**:
   - `telemetry_api_requests_total` and `telemetry_api_request_duration` record the synchronous HTTP endpoint outcome (`endpoint="/api/v1/events"`).
   - `telemetry_events_ingested_total` (`eventType`, `sourceService`, `severity`) and `telemetry_event_processing_duration` record background ingestion completion.
   - `telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}` records background `EventStore` persistence failures without failing the HTTP response.
