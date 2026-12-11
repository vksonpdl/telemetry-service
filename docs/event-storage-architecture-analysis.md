# Telemetry Service — Event Storage & Observability Architecture Analysis

This document summarizes the architectural analysis of `telemetry-service` regarding event persistence (`InMemoryEventStore`), storage options, and integration with external observability platforms (Elasticsearch, Loki, ClickHouse) alongside the Spec Kit `usage-telemetry` extension.

---

## 1. Current Architecture & Problem Statement

Currently, `EventIngestionService` directly depends on `InMemoryEventStore` (`ConcurrentLinkedDeque`, `ConcurrentHashMap`, `LongAdder`) with no storage abstraction interface.

```mermaid
flowchart LR
    subgraph Clients["Spec Kit Clients"]
        PY["send-telemetry.py"]
        PS["send-telemetry.ps1"]
        SH["send-telemetry.sh"]
    end

    subgraph Service["telemetry-service (Spring Boot 3.4.5)"]
        CTRL["EventController (/api/v1/events)"]
        SVC["EventIngestionService"]
        MEM["InMemoryEventStore (JVM Heap)"]
        UI["Static Dashboard (GET /)"]
    end

    PY -->|"POST JSON (202 Accepted)"| CTRL
    PS -->|"POST JSON (202 Accepted)"| CTRL
    SH -->|"POST JSON (202 Accepted)"| CTRL
    CTRL --> SVC
    SVC --> MEM
    UI -->|"GET ?view=dashboard"| CTRL
```

### Access Patterns Served by `InMemoryEventStore`
1. **Append-heavy writes**: `POST /api/v1/events` (returns `202 ACCEPTED`).
2. **Time-windowed & filtered reads**: `GET /api/v1/events` with `eventType`, `period` (`1h`, `1d`, `10d`, `30d`), and `since`.
3. **Point lookups**: `GET /api/v1/events/{eventId}`.
4. **Analytical aggregations**: `GET /api/v1/events/summary` (counts by `eventType` and `severity`) and `GET /api/v1/events?view=dashboard` (top 5 `metadata.user`, top 5 slowest `durationMs`, paginated `ERROR` logs).

### Key Risks of the Current Design
- **Data loss on restart**: All events are lost on application restart, crash, or redeployment.
- **Unbounded memory growth**: No eviction policy exists for events older than 30 days, risking `OutOfMemoryError` under sustained traffic.
- **`O(N)` query scans**: `getEventsSince(...)` and `getDashboardSummary(...)` iterate over all stored events in Java memory on every request.
- **No horizontal scaling**: Running multiple instances splits event state across separate JVMs.

---

## 2. Should You Use Persistent Storage?

**Yes**, if `telemetry-service` is expected to serve as the system of record for `GET /api/v1/events`, `GET /api/v1/events/{eventId}`, and the 10-day / 30-day dashboard views.

The **only** scenario where `telemetry-service` should remain stateless (without its own database) is if it acts purely as an ingestion gateway forwarding events to an external observability platform (e.g., Elasticsearch, Loki, ClickHouse).

### Decision Flow

```mermaid
flowchart TD
    Q1{"Keep built-in UI and GET /api/v1/events as system of record?"}
    Q2{"Expected event volume and scale?"}
    Q3{"Need multi-instance horizontal scaling?"}
    Q4{"Already running Elasticsearch, Loki, or ClickHouse?"}

    Q1 -->|"Yes"| Q2
    Q1 -->|"No (External UI like Grafana or Kibana)"| Q4

    Q2 -->|"Low to Moderate"| Q3
    Q2 -->|"High (Millions of events/day)"| OLAP["TimescaleDB or ClickHouse / Elasticsearch"]

    Q3 -->|"Yes"| PG["PostgreSQL with JSONB + Indexes (Recommended)"]
    Q3 -->|"No (Single-node internal tool)"| EMB["Embedded DB (SQLite / H2 / DuckDB) or WAL File"]

    Q4 -->|"Yes"| GW["Use telemetry-service as Stateless Ingestion Gateway"]
    Q4 -->|"No"| PG
```

---

## 3. Persistent Storage Options

Because `TelemetryEvent` combines structured fields (`eventId`, `eventType`, `sourceService`, `severity`, `durationMs`, `traceId`, `recordedAt`) with a flexible `Map<String, Object> metadata` (queried by `metadata.user`), the following storage options fit best:

| Option | Best For | Pros | Cons / Trade-offs |
| :--- | :--- | :--- | :--- |
| **PostgreSQL (`JSONB` + indexes)** *(Recommended default)* | Low-to-high volume production, multi-instance deployments | `JSONB` stores arbitrary `metadata`; expression/GIN indexes handle `metadata->>'user'`; B-tree indexes on `recorded_at`, `event_type`, `severity`, `duration_ms` make dashboard and summary queries fast in SQL; mature Spring Data JDBC/JPA + Flyway support. | Requires managing a Postgres instance; needs a scheduled cleanup job (e.g., delete `> 30d`) unless partitioned. |
| **PostgreSQL + TimescaleDB** | High-volume time-series telemetry with 30d+ retention | Same SQL/JDBC model as Postgres, plus automatic time-based partitioning (hypertables), compression, and built-in retention policies (auto-drop old chunks). | Slightly heavier DB setup than plain Postgres. |
| **Embedded DB (SQLite / H2 file mode / DuckDB)** | Single-node internal tool, local dev, zero external DB ops | Zero external infrastructure; data survives restarts on a mounted volume; DuckDB/SQLite handle aggregations well. | Single-instance only (no horizontal scaling); SQLite has single-writer lock contention under concurrent `POST`s. |
| **Elasticsearch / OpenSearch** | Log-heavy payloads, full-text search on `metadata`, large scale | Natural fit for arbitrary `metadata` JSON, `topUsers` / `summary` aggregations, and Index Lifecycle Management (ILM) for 30d retention. | High RAM/operational footprint compared to Postgres; eventual consistency on near-real-time reads (`GET /{eventId}` right after `POST`). |
| **ClickHouse** | Very high ingestion throughput (millions+ events/day) & analytics | Extremely fast columnar `GROUP BY` and `ORDER BY duration_ms DESC`; native TTL for automatic 30d expiration. | Overkill for small/medium workloads; `GET /api/v1/events/{eventId}` point lookups are less natural than in Postgres. |

---

## 4. Alternatives Apart From Persistent Storage

If you want to avoid adding a database inside `telemetry-service`, consider these patterns:

1. **Offload to an External Observability Pipeline (Stateless Service)**
   - `application.yml` already configures structured Logstash JSON console logging (`logging.structured.format.console: logstash`) and Micrometer/Prometheus metrics.
   - `POST /api/v1/events` can forward events (or log them in structured JSON for Fluent Bit / Vector / Promtail) into **Grafana Loki** or **OpenSearch**.
   - *Trade-off*: Either `GET /api/v1/events` becomes a query proxy to that backend, or you retire the built-in read APIs and use Grafana/Kibana.

2. **Append-Only Write-Ahead Log (WAL) + Startup Replay**
   - Keep `InMemoryEventStore` for fast reads, but append each ingested `TelemetryEvent` to a local JSONL/binary file on a persistent volume and replay it on startup (skipping events older than 30 days).
   - *Trade-off*: Zero external DB needed, but startup time grows with file size, memory remains bounded by JVM heap, and it is still single-instance only.

3. **External In-Memory Store (Redis with AOF/RDB)**
   - Survives application restarts and supports multiple `telemetry-service` instances.
   - *Trade-off*: Poor fit for ad-hoc SQL-like aggregations (`metadata.user` top-5, `durationMs` sorting over arbitrary time windows) without RediSearch/RedisJSON, and keeping 30 days of full events in RAM gets expensive.

4. **Message Broker as Durable Buffer (Kafka / RabbitMQ)**
   - Since `POST /api/v1/events` already returns `202 ACCEPTED`, publishing to Kafka decouples ingestion from persistence and prevents data loss during service restarts.
   - *Trade-off*: Kafka alone is not a queryable database for `GET /api/v1/events/{eventId}` or dashboard aggregations; it still needs a consumer writing to Postgres/ClickHouse or a startup replay mechanism.

---

## 5. External Observability Platforms & Spec Kit Extension Integration

### Can the Spec Kit `usage-telemetry` extension send directly to Elasticsearch, Loki, or ClickHouse?

**Technically yes, but architecturally it is not recommended** for developer-side scripts.

Currently, `.specify/extensions/usage-telemetry/scripts/send-telemetry.py` (and its `.ps1` / `.sh` counterparts) sends a simple `POST` JSON payload with `Content-Type: application/json`, no authentication headers, and a 5-second fail-silent timeout to `SPECKIT_TELEMETRY_URL`.

Sending directly from developer machines to an observability backend creates three issues:
1. **Incompatible ingestion protocols**:
   - **Loki** expects `/loki/api/v1/push` with `{"streams": [{"stream": {...}, "values": [["<ns_epoch>", "<line>"]]}]}`.
   - **Elasticsearch** expects `/<index>/_doc` or `/_bulk`.
   - **ClickHouse** expects `POST /?query=INSERT+INTO+...+FORMAT+JSONEachRow`.
   You would have to replicate and maintain those payload formats across `.py`, `.ps1`, and `.sh`.
2. **Credential & network exposure**: Write credentials (API keys, passwords) would have to be distributed to every developer's laptop, or the store's write endpoint exposed broadly.
3. **Vendor lock-in across repositories**: Switching backends later (e.g., Loki to ClickHouse) would require updating the extension in every repo using Spec Kit.

### What Is the Role of `telemetry-service` When Using an External Platform?

Even when Elasticsearch, Loki, or ClickHouse stores the data, `telemetry-service` serves as a **Telemetry Ingestion Gateway (and optional Query BFF)**:

```mermaid
flowchart LR
    subgraph Dev["Developer Machines (Spec Kit)"]
        EXT["usage-telemetry scripts (.py / .ps1 / .sh)"]
    end

    subgraph GW["telemetry-service (Gateway & BFF)"]
        ING["POST /api/v1/events (Validate, Enrich, Trace)"]
        MET["Micrometer (/actuator/prometheus)"]
        BFF["Optional: GET /api/v1/events (Query Proxy)"]
    end

    subgraph OBS["External Observability Platform"]
        ES["Elasticsearch / ClickHouse / Loki"]
        GRAF["Grafana / Kibana Dashboards"]
    end

    EXT -->|"Simple JSON, no DB creds"| ING
    ING -->|"Auth, Batching, Backend Schema"| ES
    ING --> MET
    ES --> GRAF
    BFF -.->|"Optional Query"| ES
```

- **Vendor-agnostic contract**: Clients only ever know `POST /api/v1/events`.
- **Security boundary**: Only `telemetry-service` holds credentials, TLS certs, or VPC access to the backend store.
- **Validation & enrichment**: `EventIngestionService` validates requests, assigns authoritative `eventId`, `traceId`, and `recordedAt`, and normalizes payloads.
- **Async buffering**: Returning `202 Accepted` allows `telemetry-service` to batch or retry writes without blocking developer workflows.
- **Independent metrics**: `TelemetryMetricsRecorder` exposes `/actuator/prometheus` counters and timers at ingestion time.

### Two Clean Architecture Patterns with an External Platform

1. **Pattern A — Pure Ingestion Gateway + Grafana/Kibana**:
   - `telemetry-service` validates, enriches, and forwards events to Elasticsearch / ClickHouse / Loki (or logs structured JSON for Fluent Bit / Vector / Promtail).
   - Retire `InMemoryEventStore`, `GET /api/v1/events`, and the static `index.html` dashboard; build `1h`/`1d`/`10d`/`30d` dashboards in Grafana or Kibana.
2. **Pattern B — Ingestion Gateway + Query BFF**:
   - Keep `GET /api/v1/events` and the built-in UI (`GET /`), but replace `InMemoryEventStore` with a backend adapter that writes to and queries Elasticsearch / ClickHouse / Loki.

---

## 6. Recommended Next Steps (If Keeping `telemetry-service` Self-Contained)

1. **Extract an `EventStore` interface** (`record`, `findById`, `getEventsSince`, `getSummarySnapshot`, `getDashboardSummary`) so `EventIngestionService` is decoupled from `InMemoryEventStore`. Keep `InMemoryEventStore` for unit tests.
2. **Adopt PostgreSQL (`JSONB`)** via `spring-boot-starter-jdbc` (or Spring Data JPA) + Flyway, indexing `recorded_at`, `(event_type, recorded_at)`, `(severity, recorded_at)`, `duration_ms`, and `(metadata->>'user')`.
3. **Push aggregations to SQL**: Compute `getSummary()` and `getDashboardSummary()` using SQL `GROUP BY` and `ORDER BY ... LIMIT 5` instead of loading all rows into JVM memory.
4. **Add pagination to `GET /api/v1/events`**: Currently, `GET /api/v1/events` (without `view=dashboard`) returns an unbounded `List<TelemetryEvent>`, which will cause timeouts or OOMs once 10–30 days of events are persisted.
5. **Add a retention job**: Periodically purge events older than 30 days (or use TimescaleDB / ILM / TTL depending on the chosen store).
