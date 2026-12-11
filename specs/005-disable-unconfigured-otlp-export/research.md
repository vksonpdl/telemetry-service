# Research: Remove OTLP Span Export

**Date**: 2026-12-11

## Decisions

### Remove the OTLP trace exporter, retain local tracing and metrics

- **Decision**: Remove the application's OTLP span-export capability and its exporter-specific runtime configuration. Retain Micrometer Tracing with the OpenTelemetry bridge so request observations and `traceId`/`spanId` log correlation continue, and retain the Prometheus registry and scrape endpoint.
- **Rationale**: Spring Boot documents the Micrometer tracing bridge and OTLP exporter as separate dependencies. Its tracing support adds correlation IDs to logs by default when Micrometer Tracing is active. The OTLP exporter can therefore be removed without intentionally removing local trace context or Prometheus metrics.
- **Alternatives considered**:
  - Keep the exporter dependency and set its enabled property to false: rejected because the clarified requirement is permanent removal and environment variables must not re-enable export.
  - Remove the OpenTelemetry tracing bridge as well: rejected because it risks losing trace/span context and log correlation required by the project constitution.
- **Sources**: [Spring Boot 3.4 Tracing](https://docs.spring.io/spring-boot/3.4/reference/actuator/tracing.html), [Micrometer Tracing reference](https://docs.micrometer.io/tracing/reference/).

### Remove exporter-specific configuration and collector setup

- **Decision**: Remove OTLP trace endpoint, enablement, and timeout settings from application configuration; remove or revise operator documentation and the optional Jaeger service so they no longer advertise a supported span-export path. Keep Prometheus scrape configuration and metrics behavior.
- **Rationale**: Leaving supported-looking settings or a collector workflow would contradict the requirement that trace exporting cannot be re-enabled. Repository configuration currently documents an OTLP trace endpoint and README instructions for optional Jaeger export.
- **Alternatives considered**:
  - Leave the collector in Compose but unused: rejected because it suggests a supported integration that this feature removes.
  - Keep export flags documented as no-ops: rejected because that would be misleading; documentation should state export is unsupported.
- **Sources**: repository `src/main/resources/application.yml`, `README.md`, and `docker-compose.yml` (identified during repository exploration).

### Enforce the behavior through runtime and integration checks

- **Decision**: Verify the application context has no active OTLP span exporter and verify that configuring the previously documented enablement variables does not result in outbound span export. Separately verify trace/span log correlation and event/Prometheus behavior are preserved.
- **Rationale**: A disabled default alone would not satisfy permanent removal. Context and no-network assertions test that neither auto-configuration nor stale properties restore exporting.
- **Alternatives considered**:
  - Rely only on absence of timeout log messages: rejected because a quiet exporter could still send spans successfully.

### Treat the constitution amendment as a hard implementation prerequisite

- **Decision**: Planning artifacts may describe the requested removal, but implementation and acceptance remain blocked until a constitution amendment removing the mandatory OTLP-exporter requirement is proposed and approved under the existing governance procedure.
- **Rationale**: The current constitution requires an OTLP exporter. The user confirmed permanent removal is desired only subject to an approved amendment.
- **Alternatives considered**:
  - Claim the current constitution already permits permanent removal: rejected because Principle III explicitly requires an OTLP exporter.
- **Source**: `.specify/memory/constitution.md`, Principle III and Governance.

## Resolved Technical Context

- **Language/runtime and build**: Java 17, Spring Boot 3.x, Maven.
- **Tracing/logging**: Keep Micrometer Tracing and its OpenTelemetry bridge; rely on Spring Boot's documented correlation IDs and verify trace/span IDs remain present.
- **Exporter**: Remove the OTLP trace-export dependency and all application-managed OTLP span-export configuration.
- **Metrics**: Keep the Prometheus registry, Actuator scrape endpoint, and event-ingestion counter.
- **Storage/data**: No persistence or domain-model changes; event storage remains unchanged.
- **Validation**: JUnit 5/Maven tests, including integration coverage for no export, log correlation, event ingestion, and Prometheus metrics.
- **Unresolved research items**: None for the bounded feature scope. The constitution amendment is a governance prerequisite, not a technical unknown.
