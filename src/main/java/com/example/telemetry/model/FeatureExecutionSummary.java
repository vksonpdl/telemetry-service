package com.example.telemetry.model;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.List;

/**
 * Aggregated execution summary for a single Spec Kit feature within a dashboard time window.
 */
@Value
@Builder
public class FeatureExecutionSummary {

    String feature;
    List<String> users;
    List<String> agents;
    String status;
    long totalDurationMs;
    long commandCount;
    Instant lastExecution;
}
