# Telemetry Service

Standalone Java 17 / Spring Boot 3 REST microservice for ingesting, querying, and aggregating application telemetry events with OpenTelemetry distributed tracing, structured JSON logging, and Micrometer/Prometheus metrics.

---

## Table of Contents

- [Service Overview](#service-overview)
- [Technologies Used](#technologies-used)
- [Telemetry Observability Dashboard (`GET /`)](#telemetry-observability-dashboard-get-)
- [Functionalities & REST API Reference](#functionalities--rest-api-reference)
  - [Standardized Error Contract](#standardized-error-contract)
  - [1. Ingest Telemetry Event (`POST /api/v1/events`)](#1-ingest-telemetry-event-post-apiv1events)
  - [2. List Telemetry Events (`GET /api/v1/events`)](#2-list-telemetry-events-get-apiv1events)
  - [3. Get Telemetry Event by ID (`GET /api/v1/events/{eventId}`)](#3-get-telemetry-event-by-id-get-apiv1eventseventid)
  - [4. Get Aggregated Event Summary (`GET /api/v1/events/summary`)](#4-get-aggregated-event-summary-get-apiv1eventssummary)
- [Observability & Resilience](#observability--resilience)
- [Getting Started, Configuration & Testing](#getting-started-configuration--testing)
- [Documentation Maintenance](#documentation-maintenance)

---

## Service Overview

`telemetry-service` (`com.example:telemetry-service:1.0.0-SNAPSHOT`) provides a lightweight, observable HTTP JSON API for recording and inspecting application events across distributed systems.

- **PostgreSQL Storage (`JSONB` + Indexes)**: Events are persisted in PostgreSQL (`PostgresEventStore` via `spring-boot-starter-jdbc`, Flyway migrations, `JSONB` `metadata`, and targeted B-tree + `GIN` indexes) behind the `EventStore` abstraction, surviving restarts and deployments. `InMemoryEventStore` remains available as an opt-in non-default profile (`TELEMETRY_STORE_TYPE=in-memory`).
- **Non-Blocking Observability**: Every request is instrumented with local tracing context, structured JSON logs, and Micrometer metrics. OTLP span export is not supported.

### Repository Layout

```text
telemetry-service/
├── README.md                              # Root service documentation (this file)
├── pom.xml                                # Maven build & dependency configuration
├── src/
│   ├── main/
│   │   ├── java/com/example/telemetry/
│   │   │   ├── TelemetryServiceApplication.java
│   │   │   ├── config/                    # Observability & common meter tags
│   │   │   ├── controller/                # REST endpoints (/api/v1/events)
│   │   │   ├── exception/                 # Global JSON error handling
│   │   │   ├── model/                     # Request/response DTOs & domain types
│   │   │   ├── service/                   # Ingestion, querying, tracing & metrics
│   │   │   └── store/                     # EventStore interface, PostgresEventStore (default), InMemoryEventStore (opt-in)
│   │   └── resources/
│   │       ├── application.yml            # Server, datasource, Flyway, Actuator, tracing & logging config
│   │       ├── db/migration/              # Flyway SQL migrations (telemetry_events + indexes)
│   │       └── static/                    # Same-origin Single Page Dashboard (index.html, styles.css, app.js)
│   └── test/
│       └── java/com/example/telemetry/    # JUnit 5 unit & integration tests
├── specs/                                 # Feature specifications, plans & task lists
└── .specify/                              # Project constitution & Spec Kit metadata
```

---

## Technologies Used

| Category | Technology | Version / Artifact | Role |
|---|---|---|---|
| Language & Runtime | Java (LTS) | `17` | Core application runtime |
| Application Framework | Spring Boot | `3.4.5` (`spring-boot-starter-parent`) | REST web layer, validation, DI, configuration |
| Web & Validation | Spring Web & Jakarta Validation | `spring-boot-starter-web`, `spring-boot-starter-validation` | JSON REST endpoints and DTO bean validation |
| Build & Packaging | Apache Maven | `pom.xml` (`spring-boot-maven-plugin`) | Dependency management, build, test execution |
| Boilerplate Reduction | Lombok | `org.projectlombok:lombok` | Builders, getters/setters, constructors, `@Slf4j` |
| Testing | JUnit 5, Spring Boot Test & Testcontainers | `spring-boot-starter-test`, `org.testcontainers:postgresql` | Unit tests (no Docker) and PostgreSQL integration testing |
| Persistence | PostgreSQL, Spring JDBC & Flyway | `spring-boot-starter-jdbc`, `org.postgresql:postgresql`, `flyway-core` | Durable `JSONB` event storage, B-tree/`GIN` indexes, and startup schema migrations |
| Health & Metrics Endpoints | Spring Boot Actuator | `spring-boot-starter-actuator` | Exposes `/actuator/health`, `/metrics`, `/prometheus` |
| Distributed Tracing | Micrometer Tracing (OTel) | `io.micrometer:micrometer-tracing-bridge-otel` | Trace/span context propagation (`traceId`, `spanId`) |
| Metrics Scraping | Micrometer Prometheus Registry | `io.micrometer:micrometer-registry-prometheus` | Exposes Prometheus-formatted metrics |
| Structured Logging | Logstash Console Format | Spring Boot `logging.structured.format.console: logstash` | JSON console logs with trace/span correlation |

---

## Telemetry Observability Dashboard (`GET /`)

`telemetry-service` serves a zero-dependency Single Page Application directly from `src/main/resources/static/index.html` at `http://localhost:8080/`:

- **Global Controls**: Sticky header with live connection status badge, rolling time-window selector (`1 Hour`, `1 Day` default, `10 Days`, `30 Days`), `Last Updated` timestamp, and manual `Reload` button.
- **Top 5 Active Users**: Horizontal bar leaderboard grouped by `metadata.user` (falling back to `"Anonymous / Unknown"` when missing/blank).
- **Top 5 Slowest Operations**: Table of the 5 highest `durationMs` events in the selected window (`durationMs`, `eventId`, `eventType`, `sourceService`, `metadata.user`, `metadata.runtime`, `metadata.feature`, `metadata.agent`, `metadata.repo`).
- **Error Event Log**: Paginated (`5` rows/page) table of `ERROR`-severity events ordered newest first, with expandable error detail modal and `Previous`/`Next` controls.

---

## Functionalities & REST API Reference

All endpoints consume and produce `application/json`.

### Standardized Error Contract

All error responses return a uniform JSON payload (`ErrorResponse`):

```json
{
  "errorCode": "VALIDATION_ERROR",
  "errorMessage": "eventType is required and must not be blank"
}
```

| `errorCode` | HTTP Status | Trigger |
|---|---|---|
| `VALIDATION_ERROR` | `400 Bad Request` | Missing/blank required fields, negative `durationMs`, or blank `eventType` query param |
| `INVALID_SEVERITY` | `400 Bad Request` | `severity` value is not one of `INFO`, `WARN`, `ERROR` |
| `MALFORMED_JSON` | `400 Bad Request` | Unparseable or structurally invalid JSON body |
| `EVENT_NOT_FOUND` | `404 Not Found` | No event exists for the requested `eventId` |
| `STORAGE_UNAVAILABLE` | `503 Service Unavailable` | PostgreSQL database is unreachable, timed out, or failed a query |
| `INTERNAL_ERROR` | `500 Internal Server Error` | Unexpected unhandled server error |

---

### 1. Ingest Telemetry Event (`POST /api/v1/events`)

Validates and records an application telemetry event, attaches the active `traceId`, updates in-memory aggregations, and records custom spans and metrics.

- **Request Body** (`EventIngestionRequest`):
  - `eventType` (`string`, required, non-blank)
  - `sourceService` (`string`, required, non-blank)
  - `severity` (`string`, required, allowed values: `INFO`, `WARN`, `ERROR`)
  - `durationMs` (`number`, optional, must be `>= 0`)
  - `metadata` (`object`, optional, arbitrary key-value map)

**Example Request**:

```bash
curl -s -X POST http://localhost:8080/api/v1/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventType": "USER_LOGIN",
    "sourceService": "auth-service",
    "severity": "INFO",
    "durationMs": 42,
    "metadata": {
      "region": "us-east-1",
      "method": "oauth2"
    }
  }'
```

**Success Response (`202 Accepted`)**:

```json
{
  "eventId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "traceId": "67a9f2c8b1e4d3a09876543210fedcba",
  "status": "ACCEPTED",
  "recordedAt": "2026-12-10T10:30:00.123456Z"
}
```

**Validation Error Response (`400 Bad Request`)**:

```json
{
  "errorCode": "INVALID_SEVERITY",
  "errorMessage": "Invalid severity value. Allowed values: INFO, WARN, ERROR"
}
```

---

### 2. List Telemetry Events (`GET /api/v1/events`)

Returns persisted telemetry events in chronological order, or an aggregated dashboard projection when `view=dashboard` is specified.

- **Query Parameters**:
  - `eventType` (`string`, optional): Exact match filter (list mode). Passing a blank string returns `400 Bad Request` (`VALIDATION_ERROR`).
  - `period` (`string`, optional): Rolling lookback window (`1h`, `1d`, `10d`, `30d`). Defaults to `1d` when `view=dashboard` is used without `since`.
  - `since` (`string`, optional): ISO-8601 UTC lower-bound timestamp (mutually exclusive with `period`).
  - `metadata` (`string`, optional): `key=value` `JSONB` containment filter (list mode, e.g., `metadata=user=alice`). Malformed values return `400 Bad Request` (`VALIDATION_ERROR`).
  - `view` (`string`, optional): Set to `dashboard` to return `DashboardResponse` (`topUsers`, `slowestEvents`, and 5-item paginated `errors`).
  - `page` (`integer`, optional, default `0`): 0-based page index for `errors` when `view=dashboard` (must be `>= 0`).

**Example Requests**:

```bash
# List all events
curl -s http://localhost:8080/api/v1/events

# Filter by exact eventType and rolling period
curl -s "http://localhost:8080/api/v1/events?eventType=USER_LOGIN&period=1d"

# Filter by metadata key=value (JSONB GIN index)
curl -s "http://localhost:8080/api/v1/events?metadata=user=alice"

# Fetch aggregated dashboard projection (page 0 of errors)
curl -s "http://localhost:8080/api/v1/events?view=dashboard&period=1d&page=0"
```

**Success Response (`200 OK`)**:

```json
[
  {
    "eventId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "eventType": "USER_LOGIN",
    "sourceService": "auth-service",
    "severity": "INFO",
    "durationMs": 42,
    "metadata": {
      "region": "us-east-1",
      "method": "oauth2"
    },
    "traceId": "67a9f2c8b1e4d3a09876543210fedcba",
    "recordedAt": "2026-12-10T10:30:00.123456Z"
  }
]
```

---

### 3. Get Telemetry Event by ID (`GET /api/v1/events/{eventId}`)

Retrieves a single persisted telemetry event by its unique `eventId`.

**Example Request**:

```bash
curl -s http://localhost:8080/api/v1/events/d290f1ee-6c54-4b01-90e6-d701748f0851
```

**Success Response (`200 OK`)**:

```json
{
  "eventId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "eventType": "USER_LOGIN",
  "sourceService": "auth-service",
  "severity": "INFO",
  "durationMs": 42,
  "metadata": {
    "region": "us-east-1",
    "method": "oauth2"
  },
  "traceId": "67a9f2c8b1e4d3a09876543210fedcba",
  "recordedAt": "2026-12-10T10:30:00.123456Z"
}
```

**Not Found Response (`404 Not Found`)**:

```json
{
  "errorCode": "EVENT_NOT_FOUND",
  "errorMessage": "Event not found for id: d290f1ee-6c54-4b01-90e6-d701748f0851"
}
```

---

### 4. Get Aggregated Event Summary (`GET /api/v1/events/summary`)

Returns a point-in-time snapshot of total ingested events and counts grouped by `eventType` and `severity`.

**Example Request**:

```bash
curl -s http://localhost:8080/api/v1/events/summary
```

**Success Response (`200 OK`)**:

```json
{
  "totalEvents": 3,
  "byEventType": {
    "USER_LOGIN": {
      "INFO": 2,
      "WARN": 1
    }
  }
}
```

---

## Observability & Resilience

- **Actuator Endpoints**:
  - `GET /actuator/health` — Service health check (`show-details: always`)
  - `GET /actuator/metrics` — Micrometer metric catalog and values
  - `GET /actuator/prometheus` — Prometheus scrape endpoint
- **Distributed Tracing**:
  - Uses Micrometer Tracing with the OpenTelemetry bridge.
  - Event ingestion creates a custom span `telemetry.event.ingest` tagged with `telemetry.event.type`, `telemetry.source.service`, and `telemetry.severity`.
- **Structured JSON Logging**:
  - Console logs use the `logstash` structured JSON format and automatically include `traceId` and `spanId` for log-to-trace correlation.
- **Custom Micrometer Metrics** (tagged globally with `service=telemetry-service`):
  - `telemetry_events_ingested_total` — Counter tagged by `eventType`, `sourceService`, `severity`
  - `telemetry_events_errors_total` — Counter tagged by `errorCode`
  - `telemetry_event_processing_duration` — Timer for event ingestion processing duration
  - `telemetry_api_request_duration` — Timer tagged by `endpoint` and `outcome`
  - `telemetry_api_requests_total` — Counter tagged by `endpoint`, `outcome`, and `errorCode`
- **Resilient Telemetry Isolation**:
  - Custom span lifecycle operations and metric recording in `EventIngestionService` and `TelemetryMetricsRecorder` catch and log runtime errors without propagating exceptions.
  - OTLP span and metrics export is intentionally unavailable; legacy OTLP environment variables do not enable it.

---

## Getting Started, Configuration & Testing

### Prerequisites

- **Java**: JDK 17+
- **Maven**: Apache Maven 3.9+
- **Docker** *(for PostgreSQL / Testcontainers)*: Required for running PostgreSQL locally via Docker or executing Testcontainers PostgreSQL integration tests; unit tests run without Docker.

### Configuration (Environment Variables)

All defaults are defined in [src/main/resources/application.yml](src/main/resources/application.yml):

| Environment Variable | Default | Description |
|---|---|---|
| `SERVER_PORT` | `8080` | HTTP server port |
| `TELEMETRY_STORE_TYPE` | `postgres` | Active `EventStore` (`postgres` or `in-memory`) |
| `SPRING_DATASOURCE_URL` | None (required) | PostgreSQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | None (required) | PostgreSQL username |
| `SPRING_DATASOURCE_PASSWORD` | None (required) | PostgreSQL password |
| `SPRING_DATASOURCE_HIKARI_CONNECTION_TIMEOUT` | `2000` | HikariCP connection timeout (ms) |
| `SPRING_FLYWAY_ENABLED` | `true` | Enable/disable Flyway startup migrations |
| `TRACING_SAMPLING_PROBABILITY` | `1.0` | Trace sampling probability (`0.0`–`1.0`) |
| OTLP exporter settings | Unsupported | OTLP span or metrics export is not installed or enabled; legacy values are ignored |

### Run Locally

1. **Start PostgreSQL** (or set `TELEMETRY_STORE_TYPE=in-memory` to run without a database):

   ```bash
   docker run --name telemetry-pg -e POSTGRES_DB=telemetry -e POSTGRES_USER=telemetry -e POSTGRES_PASSWORD=telemetry -p 5432:5432 -d postgres:16-alpine
   ```

2. **Start the service** (Flyway automatically initializes `telemetry_events` and indexes on startup):

   ```bash
   mvn spring-boot:run
   ```

### Run Automated Tests

Execute the full JUnit 5 unit and integration test suite:

```bash
mvn test
```

---

## Documentation Maintenance

Per the project's [Constitution](.specify/memory/constitution.md) (`Development Workflow & Quality Gates`), **this `README.md` must be updated alongside any future change** before the change is considered complete whenever it affects:

- REST endpoints, request/response schemas, validation rules, or error codes
- Technologies, framework versions, build/test tools, or runtime dependencies
- Configuration properties, environment variables, ports, or local run/test commands
- Observability signals (custom metrics, spans, structured logging, or Actuator endpoints)

Purely internal refactorings with no impact on external behavior, technologies, configuration, or operational procedures do not require a `README.md` update.
