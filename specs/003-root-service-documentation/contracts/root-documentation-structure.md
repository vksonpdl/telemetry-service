# Contract: Root Documentation & Governance Structure

**Feature**: `003-root-service-documentation` | **Date**: 2026-12-10

## 1. `README.md` Section & Content Contract

`README.md` at the repository root MUST satisfy the following structural contract:

| Section | Required Content | Verification Source in Codebase |
|---|---|---|
| Title & Overview | Service name (`telemetry-service`), purpose, in-memory storage note | `pom.xml`, `TelemetryServiceApplication.java` |
| Technologies Used | Table/list of Java 17, Spring Boot 3.4.5, Maven, Lombok, JUnit 5, Actuator, Micrometer Tracing (OTel), OTLP Exporter, Prometheus Registry, Docker Compose (Jaeger) | `pom.xml`, `docker-compose.yml` |
| Functionalities & API Reference | `POST /api/v1/events`, `GET /api/v1/events` (optional `eventType`), `GET /api/v1/events/{eventId}`, `GET /api/v1/events/summary`, plus `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`; full JSON examples, status codes, error codes (`errorCode`, `errorMessage`), and `curl` commands | `EventController.java`, `GlobalExceptionHandler.java`, `model/*.java`, `application.yml` |
| Observability & Resilience | Structured JSON logs (`traceId`, `spanId`), custom timers/counters, OTLP isolation guarantee | `ObservabilityConfig.java`, `TelemetryMetricsRecorder.java`, `application.yml` |
| Getting Started & Testing | Prerequisites, environment variables & defaults, `docker compose up -d`, `mvn spring-boot:run`, `mvn test` | `application.yml`, `docker-compose.yml`, `pom.xml` |
| Documentation Maintenance | Explicit list of update triggers and reference to `.specify/memory/constitution.md` | `.specify/memory/constitution.md` |

## 2. `.specify/memory/constitution.md` Amendment Contract

- **Version**: Bump `1.0.0` → `1.1.0` (`MINOR`), update `Last Amended` to `2026-12-10`, and record the change in the `Sync Impact Report` HTML comment.
- **Section**: `## Development Workflow & Quality Gates`
- **Mandatory Rule**: State that any change affecting microservice functionalities, REST contracts, technologies/dependencies, configuration, or operational setup MUST include a synchronized update to `README.md` before the change is accepted/merged, and quality gates/reviews MUST verify this alignment.
