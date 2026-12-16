# Getting Started, Configuration & Testing

[← Back to README](../README.md)

## Prerequisites

- **Java**: JDK 17+
- **Maven**: Apache Maven 3.9+
- **Docker** *(for PostgreSQL / Testcontainers)*: Required for running PostgreSQL locally via Docker or executing Testcontainers PostgreSQL integration tests; unit tests run without Docker.

## Configuration (Environment Variables)

All defaults are defined in [src/main/resources/application.yml](../src/main/resources/application.yml):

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
| `TELEMETRY_ASYNC_CORE_POOL_SIZE` | `4` | Core threads for background event ingestion |
| `TELEMETRY_ASYNC_MAX_POOL_SIZE` | `16` | Max threads for background event ingestion |
| `TELEMETRY_ASYNC_QUEUE_CAPACITY` | `1000` | Bounded queue capacity before returning `503 QUEUE_FULL` |
| `TELEMETRY_ASYNC_AWAIT_TERMINATION_SECONDS` | `10` | Graceful shutdown drain timeout (seconds) |
| OTLP exporter settings | Unsupported | OTLP span or metrics export is not installed or enabled; legacy values are ignored |

## Run Locally

1. **Start PostgreSQL** (or set `TELEMETRY_STORE_TYPE=in-memory` to run without a database):

   ```bash
   docker run --name telemetry-pg -e POSTGRES_DB=telemetry -e POSTGRES_USER=telemetry -e POSTGRES_PASSWORD=telemetry -p 5432:5432 -d postgres:16-alpine
   ```

2. **Start the service** (Flyway automatically initializes `telemetry_events` and indexes on startup):

   ```bash
   mvn spring-boot:run
   ```

## Run Automated Tests

Execute the full JUnit 5 unit and integration test suite:

```bash
mvn test
```
