package com.example.telemetry.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response payload returned with 202 Accepted upon successful event ingestion.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventIngestionResponse {

    private String eventId;
    private String traceId;
    private String status;
    private Instant recordedAt;
}
