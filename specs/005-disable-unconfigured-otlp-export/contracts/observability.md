# Observability Contract

## Span Export

- The service does not send spans to OTLP endpoints in any supported profile.
- `MANAGEMENT_TRACING_EXPORT_OTLP_ENABLED=true`, `OTEL_TRACES_EXPORTER=otlp`, and OTLP endpoint variables do not enable span export.
- Trace and span identifiers remain available for the service's structured log correlation.
- No collector container or OTLP listener is required to run the service.

## Existing Service Interfaces

- `POST /api/v1/events` retains its existing request contract and successful `202`/`200` behavior.
- `GET /api/v1/events/summary` retains its existing response contract.
- `GET /actuator/prometheus` remains available and includes the event-ingestion counter.
- This feature adds no REST route or response-schema changes; the existing event API contract remains authoritative.
