# Implementation Plan: Remove OTLP Span Export

**Branch**: `005-disable-unconfigured-otlp-export` | **Date**: 2026-12-11 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/005-disable-unconfigured-otlp-export/spec.md`

## Summary

Remove the service's OTLP span-export capability, exporter configuration, and collector setup while preserving local Micrometer/OpenTelemetry trace context, structured log correlation, event ingestion, and Prometheus metrics. The current constitution requires an OTLP exporter; this plan is design-only until an amendment is proposed and approved. Implementation and acceptance are blocked until that governance prerequisite is met.

## Technical Context

**Language/Version**: Java 17

**Primary Dependencies**: Spring Boot 3.x, Spring Boot Actuator, `micrometer-tracing-bridge-otel` (retain), `opentelemetry-exporter-otlp` (remove), and `micrometer-registry-prometheus` (retain)

**Storage**: No changes; telemetry events continue using the existing in-memory store.

**Testing**: JUnit 5 through Maven (`mvn test`)

**Target Platform**: Java 17 service; local and Docker Compose development environments

**Project Type**: Spring Boot JSON web service

**Performance Goals**: No regression to event ingestion or metrics scraping; eliminate background OTLP span-export attempts.

**Constraints**: Preserve trace/span correlation in structured logs and the Prometheus event counter. Update the root README with observability and deployment changes. Do not implement or accept permanent exporter removal until the required constitution amendment is approved.

**Scale/Scope**: No new endpoints, event fields, persistence, or migrations. Changes are limited to tracing exporter dependencies/configuration, deployment/docs, and focused regression tests.

## Constitution Check

*GATE: Pass for Phase 0/1 design only. Implementation gate remains blocked pending formal approval of a constitution amendment.*

| Principle or gate | Status | Plan constraint |
|---|---|---|
| I. Standardized Technology Stack | Pass | Retain Java 17, Spring Boot 3.x, Maven, and JUnit 5. |
| II. Uniform JSON REST & Error Contracts | Pass | Existing REST contracts and error behavior do not change. |
| III. Observability & Telemetry | **Blocked pending amendment** | Current constitution requires an OTLP exporter. The requested design removes it; preserve tracing/log correlation and Prometheus, and do not implement until an amendment is proposed and approved. |
| IV. Resilient Telemetry Isolation | Pass | Event ingestion and metrics remain available without a collector. |
| README synchronization | Pass when implemented | Update root README for dependency, configuration, local Compose, and operational changes. |
| Quality gates | Pass when implemented | Add/update JUnit 5 tests and pass Maven checks before merging. |

This plan does not amend or override the constitution. The governance amendment and its approval are prerequisites to implementation; a later constitution check must confirm the approved text removes the conflict.

## Project Structure

### Documentation (this feature)

```text
specs/005-disable-unconfigured-otlp-export/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/
    └── observability.md
```

### Source Code (repository root)

```text
pom.xml
docker-compose.yml
README.md
src/
├── main/
│   ├── java/com/example/telemetry/config/ObservabilityConfig.java
│   └── resources/application.yml
└── test/
    └── java/com/example/telemetry/controller/OtlpResilienceIntegrationTest.java
```

**Structure Decision**: Keep the existing single Maven/Spring Boot service layout. Modify only observability dependencies/configuration, the optional collector deployment/documentation, and focused tests. No new application module or domain layer is needed.

## Phase 0: Outline & Research

Research decisions are recorded in [research.md](research.md). The design retains Micrometer tracing and Prometheus while removing the OTLP span-export dependency and its advertised setup. The approved constitution amendment remains an explicit governance prerequisite; research does not imply approval.

## Phase 1: Design & Contracts

- [data-model.md](data-model.md) records that no domain or persistence model changes are needed.
- [contracts/observability.md](contracts/observability.md) defines the no-span-export contract and unchanged event/metrics interfaces.
- [quickstart.md](quickstart.md) describes focused automated and manual validation.
- The existing REST API schema remains unchanged; no duplicate OpenAPI document is introduced.

### Post-Design Constitution Check

| Principle or gate | Status | Result |
|---|---|---|
| I. Standardized Technology Stack | Pass | No language, framework, or build-tool change. |
| II. Uniform JSON REST & Error Contracts | Pass | Existing endpoints and JSON contracts remain unchanged. |
| III. Observability & Telemetry | **Blocked pending amendment** | Design removes OTLP span export but preserves trace/span log correlation and Prometheus. Implementation cannot proceed until an approved amendment resolves the exporter requirement. |
| IV. Resilient Telemetry Isolation | Pass | The service remains usable without an exporter or collector. |
| README synchronization | Required | Operational and configuration documentation must be synchronized during implementation. |
| Quality gates | Required | JUnit 5 and Maven checks must pass before acceptance. |

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Current Principle III requires an OTLP exporter, while the feature removes OTLP span-export support. | The user clarified permanent removal as the goal, conditional on an approved constitution amendment. | Keeping the exporter inactive would avoid a governance conflict but contradicts the clarified feature scope. No implementation is authorized until the amendment is approved. |
