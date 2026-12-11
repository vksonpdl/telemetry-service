package com.example.telemetry.model;

import lombok.Builder;
import lombok.Value;

import java.util.List;

/**
 * Paginated slice of ERROR-severity telemetry events for the dashboard error log.
 */
@Value
@Builder
public class ErrorPageResponse {

    List<TelemetryEvent> content;
    int page;
    int size;
    long totalElements;
    int totalPages;
}
