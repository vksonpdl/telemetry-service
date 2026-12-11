<!--
Sync Impact Report:
- Version change: 1.1.0 -> 2.0.0
- Removed requirements:
  - Mandatory OTLP exporter dependency
  - OTLP span/metrics export support
- Modified principles:
  - Observability remains mandatory, but export is limited to local tracing context and Prometheus metrics
- Added rules:
  - OTLP span export remains unavailable unless the constitution is amended again
- Follow-up TODOs: None
-->

# Telemetry Service Constitution

## Core Principles

### I. Standardized Technology Stack
The service MUST be built on Java 17 using the latest Spring Boot 3.x release compatible with Java 17, with Apache Maven for build and dependency management. Boilerplate code reduction MUST use Lombok, and automated testing MUST use JUnit 5.

*Rationale*: Standardizing on an LTS Java runtime and a cohesive Spring Boot 3.x toolchain ensures predictable builds, consistent dependency resolution, and long-term maintainability.

### II. Uniform JSON REST & Error Contracts
All REST API endpoints MUST produce and consume standard JSON (`application/json`) responses. All error responses MUST return a standardized JSON payload containing `errorCode` and `errorMessage` fields.

*Rationale*: Uniform response and error structures allow API clients, gateways, and automated tests to handle both success and failure states deterministically.

### III. Observability & Telemetry (NON-NEGOTIABLE)
Observability is mandatory across every endpoint and service operation:
- The application MUST include Spring Boot Actuator, Micrometer Tracing with the OpenTelemetry bridge, and a Prometheus registry.
- OTLP span export MUST remain unavailable; external tracing backends are out of scope unless the constitution is amended again.
- Every HTTP request and service operation MUST emit structured logs containing `traceId` and `spanId`.
- Every REST endpoint MUST record custom latency timers and tagged counters for both success and error outcomes, with error counters tagged by `errorCode`.

*Rationale*: Correlated distributed traces, structured logs, and per-endpoint outcome/latency metrics are essential for production diagnostics and reliability monitoring.

### IV. Resilient Telemetry Isolation
Telemetry collection and export failures (such as an unreachable OTLP collector or transient metrics/logging sink errors) MUST NEVER degrade, block, or break core REST API functionality.

*Rationale*: Observability infrastructure must remain strictly non-intrusive so that downstream telemetry outages cannot cause cascading API failures.

## Technology Stack & Runtime Constraints

- **Language & Runtime**: Java 17 (LTS)
- **Application Framework**: Latest Spring Boot 3.x compatible with Java 17
- **Build Tool**: Apache Maven
- **Code Generation**: Lombok
- **Testing Framework**: JUnit 5
- **API Format**: Standard JSON (`application/json`); standardized error payload with `errorCode` and `errorMessage`
- **Observability Stack**: Spring Boot Actuator, Micrometer Tracing (OpenTelemetry bridge), Prometheus registry

## Development Workflow & Quality Gates

- Every new REST endpoint and service operation MUST include JUnit 5 tests verifying functional behavior, standard JSON success/error payloads (`errorCode` and `errorMessage`), structured log correlation (`traceId`, `spanId`), custom latency timers, and tagged success/error counters.
- Code reviews and quality gates MUST verify that telemetry export failures are isolated and cannot propagate exceptions to API callers.
- Any change affecting microservice functionalities, REST contracts, technologies or dependencies, configuration, observability signals, or operational setup MUST include a synchronized update to the root `README.md` before the change is accepted; code reviews and quality gates MUST verify this alignment.
- All Maven build and test checks MUST pass prior to merging changes.

## Governance

This Constitution supersedes all other local coding conventions and informal practices for the Telemetry Service.

- **Amendment Procedure**: Amendments require a documented proposal specifying the rule changes, rationale, and any required migration plan for existing code or tests, followed by maintainer approval.
- **Versioning Policy**: Constitution versions follow semantic versioning (`MAJOR.MINOR.PATCH`):
  - `MAJOR`: Backward-incompatible governance changes, principle removals, or redefinitions.
  - `MINOR`: Addition of a new principle/section or material expansion of existing mandatory rules.
  - `PATCH`: Clarifications, wording refinements, or non-semantic fixes.
- **Compliance Review**: All feature specifications, implementation plans, task lists, and pull requests MUST be verified for compliance with these principles before acceptance.

**Version**: 2.0.0 | **Ratified**: 2026-12-08 | **Last Amended**: 2026-12-11
