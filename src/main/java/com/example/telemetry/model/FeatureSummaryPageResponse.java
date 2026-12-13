package com.example.telemetry.model;

import lombok.Builder;
import lombok.Value;

import java.util.List;

/**
 * Paginated slice of feature execution summaries for the dashboard.
 */
@Value
@Builder
public class FeatureSummaryPageResponse {

    List<FeatureExecutionSummary> content;
    int page;
    int size;
    long totalElements;
    int totalPages;
}
