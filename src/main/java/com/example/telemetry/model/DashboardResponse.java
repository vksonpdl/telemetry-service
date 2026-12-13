package com.example.telemetry.model;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.List;

/**
 * Aggregated single-round-trip projection for the Telemetry Observability Dashboard.
 */
@Value
@Builder
public class DashboardResponse {

    String period;
    Instant since;
    Instant generatedAt;
    List<TopUserCount> topUsers;
    ErrorPageResponse errors;
    FeatureSummaryPageResponse features;
}
