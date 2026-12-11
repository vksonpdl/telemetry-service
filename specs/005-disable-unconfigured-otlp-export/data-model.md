# Data Model: Remove OTLP Span Export

**Date**: 2026-12-11

## Scope

This feature changes observability export behavior only. It adds no stored entities, fields, relationships, or lifecycle states.

## Existing Data and Signals Preserved

| Entity or signal | Feature impact |
|---|---|
| Telemetry event | Existing event fields, validation, ordering, and in-memory lifecycle remain unchanged. |
| `telemetry_events_ingested_total` | Continues to count accepted events and remain available through the existing Prometheus scrape endpoint. |
| Request trace/span context | Remains available for structured log correlation; it is not exported to an OTLP collector. |

No schema migration or data migration is required.
