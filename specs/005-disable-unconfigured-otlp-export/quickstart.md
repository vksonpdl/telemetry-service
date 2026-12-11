# Quickstart: Remove OTLP Span Export

**Date**: 2026-12-11

## Prerequisites

- Java 17 and Maven are available.
- No OTLP collector is required.
- The constitution amendment removing the mandatory-exporter requirement must be approved before implementation or acceptance.

## Automated Validation

From the repository root, run:

```powershell
mvn test
```

The test suite should verify all of the following:

1. The application context starts without an active OTLP span exporter.
2. Setting `MANAGEMENT_TRACING_EXPORT_OTLP_ENABLED=true` and `OTEL_TRACES_EXPORTER=otlp` does not cause spans to be sent to a configured test endpoint.
3. Structured request logs continue to include trace and span correlation identifiers.
4. Event ingestion and the event summary continue to work, and the Prometheus endpoint reports the updated `telemetry_events_ingested_total` counter.
5. Normal operation without a collector produces no OTLP HTTP exporter timeout errors.

## Manual Smoke Check

1. Start the service with `mvn spring-boot:run`, without starting Jaeger or another collector.
2. Submit a valid event using the existing request example in the root README.
3. Confirm the request is accepted and the summary endpoint remains available.
4. Fetch `GET /actuator/prometheus`; confirm HTTP `200` and that `telemetry_events_ingested_total` reflects the submitted event.
5. Review the service logs after at least five minutes and confirm there are no span-export timeout errors and trace/span correlation remains present.

See [the observability contract](contracts/observability.md) for the behaviors this feature must preserve or remove.
