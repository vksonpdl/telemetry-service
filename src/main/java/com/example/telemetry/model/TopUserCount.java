package com.example.telemetry.model;

import lombok.Builder;
import lombok.Value;

/**
 * Aggregated event count for a single user within a dashboard time window.
 */
@Value
@Builder
public class TopUserCount {

    String user;
    long count;
}
