# Research & Technical Decisions: Event Telemetry Service API

**Feature**: `001-event-telemetry-api` | **Date**: 2026-12-08

## 1. Spring Boot & Java 17 Baseline

- **Decision**: Use Java 17 LTS with Spring Boot `3.4.5` (via `spring-boot-starter-parent`) and Apache Maven.
- **Rationale**: Spring Boot 3.4.x is the mature 3.x release line supporting Java 17 with first-class Micrometer Tracing, OpenTelemetry OTLP support, and built-in structured logging (`logging.structured.format.console`).
- **Alternatives Considered**:
  - Spring Boot 3.2.x/3.3.x: Older 3.x lines lacking built-in structured JSON logging without third-party Logback encoders.
  - Spring Boot 4.x: Outside the constitution-mandated Spring Boot 3.x constraint.

## 2. Tracing & OTLP Export (`micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp`)

- **Decision**: Use `io.micrometer:micrometer-tracing-bridge-otel` paired with `io.opentelemetry:opentelemetry-exporter-otlp`, and create custom spans via Micrometer's `io.micrometer.tracing.Tracer` (`tracer.nextSpan().name("telemetry.event.ingest")`) wrapped in `try (Tracer.SpanInScope ws = tracer.withSpan(span))`.
- **Rationale**: Using Micrometer's `Tracer` backed by the OpenTelemetry bridge automatically propagates `traceId` and `spanId` into SLF4J MDC for every HTTP request and service operation, exports spans via OTLP when enabled, and avoids dual-tracer context mismatches.
- **Alternatives Considered**:
  - Direct OpenTelemetry SDK `GlobalOpenTelemetry` calls without Micrometer bridge: Would bypass Spring Boot Actuator/Micrometer MDC propagation and require manual context bridging.

## 3. Configurable & Resilient OTLP Export

- **Decision**: Configure OTLP trace and metric export in `application.yml` using environment-variable-backed properties (`OTLP_TRACING_ENABLED`, `OTLP_METRICS_ENABLED`, `MANAGEMENT_OTLP_TRACING_ENDPOINT`, `MANAGEMENT_OTLP_METRICS_URL`) defaulting to disabled (`false`) locally when no collector is present, and pointing to `http://localhost:4318/v1/traces` and `http://localhost:4318/v1/metrics` when enabled. Additionally, wrap any telemetry recording/export interactions defensively so telemetry failures can never propagate to REST controllers.
- **Rationale**: Satisfies both the user requirement ("runs cleanly locally even without an OTLP collector") and Constitution Principle IV ("Telemetry export failures must never break API functionality"). When a user starts the included `docker-compose.yml` (Jaeger all-in-one with OTLP receiver on ports 4317/4318) and sets `OTLP_TRACING_ENABLED=true`, traces export immediately; when unset, the app starts and runs with zero connection-refused noise. Even when enabled against an unreachable collector, OpenTelemetry's batch span processor and Micrometer's OTLP meter registry export asynchronously on background threads without failing API requests.
- **Alternatives Considered**:
  - Enabling OTLP export unconditionally at startup: Causes noisy background retry/connection-refused logs during local development without a running collector.

## 4. Structured Logging with `traceId` and `spanId`

- **Decision**: Enable Spring Boot 3.4+ built-in structured JSON logging (`logging.structured.format.console: logstash`) combined with Micrometer Tracing MDC (`traceId`, `spanId`), and log at HTTP request boundary and service operation boundary.
- **Rationale**: Built-in `logstash` structured format emits single-line JSON logs containing timestamp, level, logger, message, and all MDC fields (`traceId`, `spanId`) without adding external logging dependencies.
- **Alternatives Considered**:
  - `logstash-logback-encoder` third-party dependency: Unnecessary in Spring Boot 3.4+.
  - Plain-text console pattern: Harder for log aggregators to parse than structured JSON.

## 5. Metrics & Prometheus Registry (`micrometer-registry-prometheus`)

- **Decision**: Expose `/actuator/health`, `/actuator/metrics`, and `/actuator/prometheus` via `management.endpoints.web.exposure.include: health,metrics,prometheus`. Record:
  1. `telemetry_events_ingested_total` (`Counter` tagged by `eventType`, `sourceService`, `severity`)
  2. `telemetry_events_errors_total` (`Counter` tagged by `errorCode`)
  3. `telemetry_event_processing_duration` (`Timer` measuring event ingestion processing)
  4. Endpoint-level latency timer (`telemetry_api_request_duration`) and tagged outcome counters (`telemetry_api_requests_total` tagged by `endpoint`, `outcome`, `errorCode`) to satisfy Constitution Principle III across all REST endpoints.
- **Rationale**: Meets all explicit metric names in the spec and satisfies the constitution's requirement that every REST endpoint records latency timers and tagged success/error counters.
- **Alternatives Considered**:
  - Relying solely on Spring Boot's default `http.server.requests` timer: Does not provide custom tagged `errorCode` counters on error outcomes.

## 6. Thread-Safe In-Memory Event Store

- **Decision**: Use `ConcurrentHashMap<String, ConcurrentHashMap<Severity, LongAdder>>` alongside a `LongAdder` for total count (and an optional `ConcurrentHashMap<String, TelemetryEvent>` or bounded/concurrent collection if needed for inspection) to store and aggregate ingested events.
- **Rationale**: `ConcurrentHashMap` + `LongAdder` provides lock-free, high-concurrency atomic increments and safe iteration for `GET /api/v1/events/summary` without synchronization bottlenecks.
- **Alternatives Considered**:
  - `synchronized` `HashMap`: Introduces contention under concurrent ingestion.

## 7. Local Jaeger/OTLP Collector (`docker-compose.yml`)

- **Decision**: Provide a root `docker-compose.yml` running `jaegertracing/all-in-one:latest` with OTLP enabled (`COLLECTOR_OTLP_ENABLED=true`), exposing UI on `16686`, OTLP gRPC on `4317`, and OTLP HTTP on `4318`.
- **Rationale**: Jaeger all-in-one natively ingests OTLP traces over HTTP (`4318`) and gRPC (`4317`) and provides an immediate local UI at `http://localhost:16686` to inspect end-to-end spans.
- **Alternatives Considered**:
  - Full OpenTelemetry Collector + Jaeger + Prometheus stack: Heavier setup than needed for optional local trace verification.
