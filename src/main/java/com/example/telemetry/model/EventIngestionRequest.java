package com.example.telemetry.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Inbound JSON payload for event ingestion via POST /api/v1/events.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventIngestionRequest {

    @NotBlank(message = "eventType is required and must not be blank")
    private String eventType;

    @NotBlank(message = "sourceService is required and must not be blank")
    private String sourceService;

    @NotNull(message = "severity is required (allowed: INFO, WARN, ERROR)")
    private Severity severity;

    @PositiveOrZero(message = "durationMs must be zero or positive")
    private Long durationMs;

    private Map<String, Object> metadata;
}
