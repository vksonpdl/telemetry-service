package com.example.telemetry.model;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.Map;

/**
 * Domain representation of an ingested application event.
 */
@Value
@Builder
public class TelemetryEvent {

    String eventId;
    String eventType;
    String sourceService;
    Severity severity;
    Long durationMs;
    Map<String, Object> metadata;
    String traceId;
    Instant recordedAt;
}
