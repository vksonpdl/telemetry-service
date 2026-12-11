# Feature Specification: Remove OTLP Span Export

**Feature Branch**: Not specified

**Created**: 2026-12-11

**Status**: Draft

**Input**: GitHub issue #1, “Disable Unconfigured OTLP Span Export in telemetry-service”

## Clarifications

### Session 2026-12-11

- Q: Do you want OTLP support removed entirely, or only disabled by default while remaining available as an opt-in? → A: Remove OTLP support entirely; exporting cannot be re-enabled.
- Q: Should the specification keep the OTLP exporter available but inactive, or make its removal contingent on amending the project constitution? → A: Permanent removal is desired; implementation must wait for an approved constitution amendment.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - No OTLP Export with Metrics Uninterrupted (Priority: P1)

As a platform engineer operating the service, I want OTLP span exporting unavailable so that no collector-dependent export errors occur and event ingestion and metrics continue to work.

**Why this priority**: Exporting to an unconfigured collector generates noisy errors, while the existing metrics and ingestion pipeline must remain available.

**Independent Test**: Run the service without an OTLP collector, submit at least 10 events, and observe logs and metrics for five minutes.

**Acceptance Scenarios**:

1. **Given** the service is running with its default configuration and no OTLP collector, **When** it runs for at least 60 seconds and handles requests, **Then** it logs no OTLP HTTP exporter timeout errors.
2. **Given** span export is disabled, **When** a valid event is submitted to `POST /api/v1/events`, **Then** it is accepted with HTTP `202` or `200`, the summary remains available at `GET /api/v1/events/summary`, and `GET /actuator/prometheus` continues to expose an increasing `telemetry_events_ingested_total` counter.
3. **Given** export-enabling environment variables are set, **When** requests are processed, **Then** the service still does not send spans to an OTLP endpoint and event ingestion remains available.

### Edge Cases

- The `local`, `dev`, and `docker` profiles do not send spans to an OTLP endpoint.
- Docker Compose deployments do not send spans, even if a collector is added or export-enabling variables are set.
- If an OTLP endpoint is configured but unavailable, event ingestion and metrics remain operational.
- Prometheus scraping and event summary behavior remain available regardless of whether a tracing collector is configured.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The service MUST NOT send spans to any OTLP endpoint in any supported configuration, including the default `localhost:4318` endpoint.
- **FR-002**: The service MUST continue accepting events and exposing `telemetry_events_ingested_total` through `GET /actuator/prometheus`, and the event summary through `GET /api/v1/events/summary`, without requiring an OTLP collector.
- **FR-003**: Setting `MANAGEMENT_TRACING_EXPORT_OTLP_ENABLED=true`, `OTEL_TRACES_EXPORTER=otlp`, or `OTEL_EXPORTER_OTLP_ENDPOINT` MUST NOT enable OTLP span export.
- **FR-004**: No local, development, Docker, or Docker Compose profile MUST send spans to an OTLP endpoint.
- **FR-005**: Where `docker-compose.yml` or `.env.example` documents the metrics-only Prometheus and Grafana setup, it MUST state that OTLP span export is unavailable.
- **FR-006**: The service MUST have no active OTLP span exporter under default configuration.

### Non-Functional Requirements

- **NFR-001 (Log Hygiene)**: During normal operation without a collector, the service MUST produce zero `ERROR`-level log entries from the OTLP HTTP exporter.
- **NFR-002 (Observability Continuity)**: Prometheus scraping MUST remain healthy (`UP`), and the `telemetry_events_ingested_total` counter MUST continue to reflect accepted events accurately.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: After at least 10 telemetry events are submitted, no span-export timeout errors appear in service logs during a five-minute observation window without a collector.
- **SC-002**: Event ingestion metrics continue reflecting submitted events, and the metrics scraper reports the service as healthy.
- **SC-003**: Configuring either or both export-enabling variables results in zero spans being received by an OTLP collector.

## Assumptions

- Prometheus and Grafana metrics scraping is the default observability setup; no tracing collector is assumed to be available.
- Existing event-ingestion, event-summary, and metrics behavior is in scope for preservation, not redesign.
- OTLP span export is intentionally removed, not merely disabled by default; no environment variable can re-enable it.
- The project constitution currently requires an OTLP exporter; permanent removal MUST NOT be implemented until a constitution amendment is proposed and approved under the governance process.
- A `.env.example` file may not exist; if absent, no new file is required solely to satisfy the documentation requirement.
