package com.example.telemetry.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Aggregated summary of ingested events grouped by eventType and severity.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventSummaryResponse {

    private long totalEvents;
    private Map<String, Map<Severity, Long>> byEventType;
}
