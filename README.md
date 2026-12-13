# Telemetry Service

Standalone Java 17 / Spring Boot 3 REST microservice for ingesting, querying, and aggregating application telemetry events with OpenTelemetry distributed tracing, structured JSON logging, and Micrometer/Prometheus metrics.

## Service Overview

`telemetry-service` (`com.example:telemetry-service:1.0.0-SNAPSHOT`) provides an observable HTTP JSON API and a same-origin Single Page Dashboard (`GET /`) for recording and inspecting application telemetry events.

- **PostgreSQL Storage (`JSONB` + Indexes)**: Persists events in PostgreSQL (`PostgresEventStore` via Spring JDBC + Flyway migrations) with an opt-in `InMemoryEventStore` (`TELEMETRY_STORE_TYPE=in-memory`).
- **Non-Blocking Observability**: Emits local tracing context (`traceId`, `spanId`), structured `logstash` JSON logs, and Micrometer/Prometheus metrics; OTLP span export is not supported.

### Repository Layout

```text
telemetry-service/
├── README.md                              # High-level overview & documentation index
├── docs/                                  # Detailed topic documentation
│   ├── dashboard.md                       # Telemetry Observability Dashboard (GET /)
│   ├── api-reference.md                   # REST API & standardized error contract
│   ├── observability.md                   # Actuator, tracing, logging, metrics & isolation
│   └── setup-and-testing.md               # Prerequisites, env vars, local run & tests
├── pom.xml                                # Maven build & dependency configuration
├── src/main/java/com/example/telemetry/   # Controllers, services, models, stores, config
├── src/main/resources/                    # application.yml, Flyway migrations, static SPA
├── src/test/java/com/example/telemetry/   # JUnit 5 unit & integration tests
├── specs/                                 # Feature specifications, plans & task lists
└── .specify/                              # Project constitution & Spec Kit metadata
```

## Technologies Used

| Category | Technology | Role |
|---|---|---|
| Runtime & Framework | Java 17 (LTS), Spring Boot `3.4.5` | REST API, validation, DI, configuration |
| Build & Codegen | Apache Maven, Lombok | Build, test execution, boilerplate reduction |
| Persistence | PostgreSQL, Spring JDBC, Flyway | `JSONB` event storage, B-tree/`GIN` indexes, migrations |
| Observability | Spring Boot Actuator, Micrometer Tracing (OTel), Prometheus, Logstash JSON | Health/metrics endpoints, trace correlation, structured logs |
| Testing | JUnit 5, Spring Boot Test, Testcontainers | Unit tests and PostgreSQL integration tests |

## Documentation Index

| Guide | Contents |
|---|---|
| [Telemetry Observability Dashboard](docs/dashboard.md) | Dashboard UI (`GET /`), global controls, Top 5 Active Users, Feature Execution Summary, Error Event Log |
| [REST API Reference](docs/api-reference.md) | Standardized error contract, `POST /api/v1/events`, `GET /api/v1/events` (list & dashboard), `GET /api/v1/events/{eventId}`, `GET /api/v1/events/summary` |
| [Observability & Resilience](docs/observability.md) | Actuator endpoints, OpenTelemetry tracing, structured JSON logging, custom Micrometer metrics, resilient isolation |
| [Getting Started, Configuration & Testing](docs/setup-and-testing.md) | Prerequisites, environment variables, local Docker/service startup, and Maven test execution |

## Quick Start

```bash
# Run the service locally (requires PostgreSQL or TELEMETRY_STORE_TYPE=in-memory)
mvn spring-boot:run

# Run the full JUnit 5 unit and integration test suite
mvn test
```

See [Getting Started, Configuration & Testing](docs/setup-and-testing.md) for PostgreSQL setup and environment variables.

## Documentation Maintenance

Per the project's [Constitution](.specify/memory/constitution.md) (`Development Workflow & Quality Gates`), **both `README.md` and the relevant `docs/*.md` guide(s) MUST be updated together** before any change is accepted whenever it affects external behavior, contracts, technologies, configuration, observability, or operational setup:

| Change Area | Files to Update |
|---|---|
| Service overview, repository layout, or technology stack | `README.md` |
| Dashboard UI widgets, controls, or pagination | [docs/dashboard.md](docs/dashboard.md) (and `README.md` if high-level summary changes) |
| REST endpoints, parameters, payloads, or error codes | [docs/api-reference.md](docs/api-reference.md) (and `README.md` if endpoint list/summary changes) |
| Actuator, tracing, logging, or Micrometer metrics | [docs/observability.md](docs/observability.md) (and `README.md` if stack/summary changes) |
| Prerequisites, environment variables, run, or test commands | [docs/setup-and-testing.md](docs/setup-and-testing.md) (and `README.md` if quick-start changes) |

Purely internal refactorings with no impact on external behavior, technologies, configuration, or operational procedures do not require documentation updates.
