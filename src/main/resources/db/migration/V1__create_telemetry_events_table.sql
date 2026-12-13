CREATE TABLE IF NOT EXISTS telemetry_events (
    event_id        VARCHAR(64)  PRIMARY KEY,
    event_type      VARCHAR(255) NOT NULL,
    source_service  VARCHAR(255) NOT NULL,
    severity        VARCHAR(16)  NOT NULL CHECK (severity IN ('INFO', 'WARN', 'ERROR')),
    duration_ms     BIGINT       CHECK (duration_ms IS NULL OR duration_ms >= 0),
    metadata        JSONB        NOT NULL DEFAULT '{}'::jsonb,
    trace_id        VARCHAR(64)  NOT NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_telemetry_events_recorded_at
    ON telemetry_events (recorded_at ASC);

CREATE INDEX IF NOT EXISTS idx_telemetry_events_type_recorded_at
    ON telemetry_events (event_type, recorded_at ASC);

CREATE INDEX IF NOT EXISTS idx_telemetry_events_severity_recorded_at
    ON telemetry_events (severity, recorded_at DESC);

CREATE INDEX IF NOT EXISTS idx_telemetry_events_duration_ms_desc
    ON telemetry_events (duration_ms DESC, recorded_at DESC)
    WHERE duration_ms IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_telemetry_events_metadata_gin
    ON telemetry_events USING GIN (metadata);
