# Observability & Resilience

[← Back to README](../README.md)

## Actuator Endpoints

- `GET /actuator/health` — Service health check (`show-details: always`)
- `GET /actuator/metrics` — Micrometer metric catalog and values
- `GET /actuator/prometheus` — Prometheus scrape endpoint

## Distributed Tracing

- Uses Micrometer Tracing with the OpenTelemetry bridge.
- Event ingestion creates a custom span `telemetry.event.ingest` (propagated into the background ingestion thread via `ContextPropagatingTaskDecorator`) tagged with `telemetry.event.type`, `telemetry.source.service`, and `telemetry.severity`.

## Structured JSON Logging

- Console logs use the `logstash` structured JSON format and automatically include `traceId` and `spanId` for log-to-trace correlation.

## Custom Micrometer Metrics

All custom metrics are tagged globally with `service=telemetry-service`:

- `telemetry_events_ingested_total` — Counter tagged by `eventType`, `sourceService`, `severity`
- `telemetry_events_errors_total` — Counter tagged by `errorCode`
- `telemetry_event_processing_duration` — Timer for event ingestion processing duration
- `telemetry_api_request_duration` — Timer tagged by `endpoint` and `outcome`
- `telemetry_api_requests_total` — Counter tagged by `endpoint`, `outcome`, and `errorCode`

## Resilient Telemetry Isolation

- Custom span lifecycle operations and metric recording in `EventIngestionService` and `TelemetryMetricsRecorder` catch and log runtime errors without propagating exceptions.
- Background `EventStore` persistence failures during async ingestion are isolated, logged with correlated `traceId`/`spanId`, and counted under `telemetry_events_errors_total{errorCode="ASYNC_INGESTION_ERROR"}` without failing the `202 Accepted` HTTP response.
- OTLP span and metrics export is intentionally unavailable; legacy OTLP environment variables do not enable it.
