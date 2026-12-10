package com.example.telemetry.service;

import com.example.telemetry.model.Severity;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Records custom Micrometer counters and latency timers with defensive isolation
 * so metric recording failures never break API functionality.
 */
@Slf4j
@Component
public class TelemetryMetricsRecorder {

    public static final String METRIC_EVENTS_INGESTED = "telemetry_events_ingested_total";
    public static final String METRIC_EVENTS_ERRORS = "telemetry_events_errors_total";
    public static final String METRIC_PROCESSING_DURATION = "telemetry_event_processing_duration";
    public static final String METRIC_API_REQUEST_DURATION = "telemetry_api_request_duration";
    public static final String METRIC_API_REQUESTS = "telemetry_api_requests_total";

    private final MeterRegistry meterRegistry;
    private final Timer processingTimer;

    public TelemetryMetricsRecorder(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        this.processingTimer = Timer.builder(METRIC_PROCESSING_DURATION)
                .description("Duration of telemetry event ingestion processing")
                .register(meterRegistry);
    }

    /**
     * Increments the ingested event counter tagged by eventType, sourceService, and severity.
     */
    public void recordEventIngested(String eventType, String sourceService, Severity severity) {
        try {
            Counter.builder(METRIC_EVENTS_INGESTED)
                    .description("Total number of successfully ingested telemetry events")
                    .tag("eventType", eventType)
                    .tag("sourceService", sourceService)
                    .tag("severity", severity.name())
                    .register(meterRegistry)
                    .increment();
        } catch (RuntimeException ex) {
            log.warn("Failed to record ingested event metric: {}", ex.getMessage());
        }
    }

    /**
     * Increments the error counter tagged by errorCode.
     */
    public void recordError(String errorCode) {
        try {
            Counter.builder(METRIC_EVENTS_ERRORS)
                    .description("Total number of telemetry event error outcomes")
                    .tag("errorCode", errorCode)
                    .register(meterRegistry)
                    .increment();
        } catch (RuntimeException ex) {
            log.warn("Failed to record error metric for errorCode={}: {}", errorCode, ex.getMessage());
        }
    }

    /**
     * Records event processing duration in nanoseconds.
     */
    public void recordProcessingDuration(long durationNanos) {
        try {
            processingTimer.record(durationNanos, TimeUnit.NANOSECONDS);
        } catch (RuntimeException ex) {
            log.warn("Failed to record event processing duration: {}", ex.getMessage());
        }
    }

    /**
     * Records endpoint-level latency timer and tagged outcome counter.
     */
    public void recordEndpointOutcome(String endpoint, String outcome, String errorCode, long durationNanos) {
        try {
            Timer.builder(METRIC_API_REQUEST_DURATION)
                    .description("REST endpoint latency duration")
                    .tag("endpoint", endpoint)
                    .tag("outcome", outcome)
                    .register(meterRegistry)
                    .record(durationNanos, TimeUnit.NANOSECONDS);

            Counter.builder(METRIC_API_REQUESTS)
                    .description("REST endpoint request outcome counter")
                    .tag("endpoint", endpoint)
                    .tag("outcome", outcome)
                    .tag("errorCode", errorCode)
                    .register(meterRegistry)
                    .increment();
        } catch (RuntimeException ex) {
            log.warn("Failed to record endpoint outcome metric for endpoint={}: {}", endpoint, ex.getMessage());
        }
    }
}
