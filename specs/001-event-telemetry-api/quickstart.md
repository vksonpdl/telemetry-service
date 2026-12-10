# Quickstart & Validation Guide: Event Telemetry Service API

**Feature**: `001-event-telemetry-api` | **Date**: 2026-12-08

## Prerequisites

- Java 17 (LTS)
- Apache Maven 3.9+
- Optional: Docker / Docker Compose (for local Jaeger OTLP collector verification)

## 1. Build and Run Tests

```bash
mvn test
```

Expected: All JUnit 5 unit and integration tests pass.

## 2. Run Locally (Without OTLP Collector)

Start the service with default configuration (OTLP export disabled by default so no collector is required):

```bash
mvn spring-boot:run
```

Expected: Application starts cleanly on port `8080` with zero OTLP connection errors.

## 3. Validate Core API Flows

### Ingest a Valid Event (`POST /api/v1/events`)

```bash
curl -i -X POST http://localhost:8080/api/v1/events \
  -H "Content-Type: application/json" \
  -d '{"eventType":"USER_LOGIN","sourceService":"auth-service","severity":"INFO","durationMs":42,"metadata":{"region":"us-east-1"}}'
```

Expected: `202 Accepted` JSON containing `eventId`, `traceId`, `status` (`"ACCEPTED"`), and `recordedAt` (see [openapi.yaml](contracts/openapi.yaml)).

### Reject Invalid Payload (`400 Bad Request`)

```bash
curl -i -X POST http://localhost:8080/api/v1/events \
  -H "Content-Type: application/json" \
  -d '{"eventType":"USER_LOGIN","sourceService":"auth-service","severity":"CRITICAL"}'
```

Expected: `400 Bad Request` JSON with `errorCode` and `errorMessage`.

### Query Event Summary (`GET /api/v1/events/summary`)

```bash
curl -s http://localhost:8080/api/v1/events/summary
```

Expected: `200 OK` JSON with `totalEvents` and `byEventType` counts grouped by `eventType` and `severity`.

## 4. Validate Actuator & Prometheus Metrics

- Health: `curl -s http://localhost:8080/actuator/health` -> `{"status":"UP"}`
- Metrics index: `curl -s http://localhost:8080/actuator/metrics`
- Prometheus scrape: `curl -s http://localhost:8080/actuator/prometheus | grep telemetry_`
  - Verify `telemetry_events_ingested_total`, `telemetry_events_errors_total`, and `telemetry_event_processing_duration` appear.

## 5. Optional: Local Jaeger / OTLP Collector Verification

Start the local Jaeger all-in-one collector:

```bash
docker compose up -d
```

Run the service with OTLP export enabled:

```bash
OTLP_TRACING_ENABLED=true OTEL_EXPORTER_OTLP_ENDPOINT=http://localhost:4318 mvn spring-boot:run
```

Send requests to `POST /api/v1/events` and open Jaeger UI at `http://localhost:16686` to inspect end-to-end traces and custom spans.

Stop Jaeger when finished:

```bash
docker compose down
```
