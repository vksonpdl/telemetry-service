package com.example.telemetry.service;

import com.example.telemetry.config.AsyncConfig;
import com.example.telemetry.exception.EventNotFoundException;
import com.example.telemetry.exception.IngestionQueueFullException;
import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.EventIngestionRequest;
import com.example.telemetry.model.EventIngestionResponse;
import com.example.telemetry.model.EventSummaryResponse;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.store.EventStore;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Core service that validates and accepts incoming telemetry events synchronously,
 * then persists them asynchronously inside a custom OpenTelemetry span while updating Micrometer metrics.
 */
@Slf4j
@Service
public class EventIngestionService {

    private static final String SPAN_NAME = "telemetry.event.ingest";
    private static final String ACCEPTED_STATUS = "ACCEPTED";
    private static final String ASYNC_INGESTION_ERROR = "ASYNC_INGESTION_ERROR";
    private static final String FALLBACK_TRACE_ID = "no-trace";
    private static final String DEFAULT_DASHBOARD_PERIOD = "1d";
    private static final String ALL_TIME_PERIOD = "all";
    private static final Map<String, Duration> PERIOD_DURATIONS = Map.of(
            "1h", Duration.ofHours(1),
            "1d", Duration.ofDays(1),
            "10d", Duration.ofDays(10),
            "30d", Duration.ofDays(30)
    );

    private final EventStore eventStore;
    private final TelemetryMetricsRecorder metricsRecorder;
    private final Tracer tracer;
    private final TaskExecutor eventIngestionExecutor;

    public EventIngestionService(
            EventStore eventStore,
            TelemetryMetricsRecorder metricsRecorder,
            Tracer tracer,
            @Qualifier(AsyncConfig.EVENT_INGESTION_EXECUTOR) TaskExecutor eventIngestionExecutor) {
        this.eventStore = eventStore;
        this.metricsRecorder = metricsRecorder;
        this.tracer = tracer;
        this.eventIngestionExecutor = eventIngestionExecutor;
    }

    /**
     * Builds the immutable event synchronously, schedules background persistence,
     * and returns an immediate acceptance acknowledgement.
     */
    public EventIngestionResponse ingest(EventIngestionRequest request) {
        String traceId = resolveTraceId(null);
        String eventId = UUID.randomUUID().toString();
        Instant recordedAt = Instant.now();

        Map<String, Object> safeMetadata = request.getMetadata() != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(request.getMetadata()))
                : Collections.emptyMap();

        TelemetryEvent event = TelemetryEvent.builder()
                .eventId(eventId)
                .eventType(request.getEventType())
                .sourceService(request.getSourceService())
                .severity(request.getSeverity())
                .durationMs(request.getDurationMs())
                .metadata(safeMetadata)
                .traceId(traceId)
                .recordedAt(recordedAt)
                .build();

        try {
            eventIngestionExecutor.execute(() -> persistEventInBackground(event));
        } catch (TaskRejectedException ex) {
            throw new IngestionQueueFullException("Event ingestion queue is full; please retry later", ex);
        }

        return EventIngestionResponse.builder()
                .eventId(eventId)
                .traceId(traceId)
                .status(ACCEPTED_STATUS)
                .recordedAt(recordedAt)
                .build();
    }

    private void persistEventInBackground(TelemetryEvent event) {
        long startNanos = System.nanoTime();
        Span customSpan = startCustomSpan(event);
        try (Tracer.SpanInScope ignored = openSpanScope(customSpan)) {
            eventStore.record(event);
            metricsRecorder.recordEventIngested(
                    event.getEventType(),
                    event.getSourceService(),
                    event.getSeverity());

            log.info("Ingested telemetry event eventId={} eventType={} sourceService={} severity={}",
                    event.getEventId(), event.getEventType(), event.getSourceService(), event.getSeverity());
        } catch (RuntimeException ex) {
            log.error("Background ingestion failed for eventId={} eventType={} sourceService={}: {}",
                    event.getEventId(), event.getEventType(), event.getSourceService(), ex.getMessage(), ex);
            metricsRecorder.recordError(ASYNC_INGESTION_ERROR);
        } finally {
            endCustomSpan(customSpan);
            metricsRecorder.recordProcessingDuration(System.nanoTime() - startNanos);
        }
    }

    /**
     * Returns an aggregated snapshot of all ingested events grouped by eventType and severity.
     */
    public EventSummaryResponse getSummary() {
        log.info("Fetching aggregated telemetry event summary");
        return EventSummaryResponse.builder()
                .totalEvents(eventStore.getTotalEvents())
                .byEventType(eventStore.getSummarySnapshot())
                .build();
    }

    /**
     * Returns persisted telemetry events in chronological order, optionally filtered by exact eventType.
     */
    public List<TelemetryEvent> getEvents(String eventType) {
        return getEvents(eventType, null, null);
    }

    /**
     * Returns persisted telemetry events in chronological order, optionally filtered by eventType and time window.
     */
    public List<TelemetryEvent> getEvents(String eventType, String period, String since) {
        return getEvents(eventType, period, since, null);
    }

    /**
     * Returns persisted telemetry events in chronological order, optionally filtered by
     * eventType, time window, and metadata key=value containment.
     */
    public List<TelemetryEvent> getEvents(String eventType, String period, String since, String metadata) {
        if (eventType != null && eventType.isBlank()) {
            throw new IllegalArgumentException("eventType filter must not be blank");
        }
        Map<String, String> metadataFilter = parseMetadataFilter(metadata);
        Instant cutoff = resolveCutoff(period, since, false);
        log.info("Fetching persisted telemetry events eventType={} period={} since={} metadata={}",
                eventType, period, since, metadata);
        if (cutoff == null && metadataFilter.isEmpty()) {
            return eventType == null ? eventStore.getAllEvents() : eventStore.getEventsByType(eventType);
        }
        return eventStore.getEventsSince(cutoff, eventType, metadataFilter);
    }

    private Map<String, String> parseMetadataFilter(String metadata) {
        if (metadata == null) {
            return Collections.emptyMap();
        }
        int separatorIdx = metadata.indexOf('=');
        if (separatorIdx <= 0 || separatorIdx == metadata.length() - 1) {
            throw new IllegalArgumentException("Invalid metadata filter. Expected format: key=value");
        }
        String key = metadata.substring(0, separatorIdx).trim();
        String value = metadata.substring(separatorIdx + 1);
        if (key.isEmpty() || value.isEmpty()) {
            throw new IllegalArgumentException("Invalid metadata filter. Expected format: key=value");
        }
        return Map.of(key, value);
    }

    /**
     * Returns an aggregated dashboard projection for the requested time window and error log page.
     */
    public DashboardResponse getDashboard(String period, String since, int page) {
        return getDashboard(period, since, page, 0);
    }

    /**
     * Returns an aggregated dashboard projection for the requested time window, error log page,
     * and feature execution summary page.
     */
    public DashboardResponse getDashboard(String period, String since, int page, int featurePage) {
        if (page < 0) {
            throw new IllegalArgumentException("Parameter 'page' must be >= 0");
        }
        if (featurePage < 0) {
            throw new IllegalArgumentException("Parameter 'featurePage' must be >= 0");
        }
        Instant cutoff = resolveCutoff(period, since, true);
        String resolvedPeriod = (since != null) ? "custom" : (period != null ? period : DEFAULT_DASHBOARD_PERIOD);
        log.info("Fetching dashboard telemetry projection period={} since={} page={} featurePage={}",
                resolvedPeriod, cutoff, page, featurePage);
        return eventStore.getDashboardSummary(cutoff, resolvedPeriod, page, featurePage);
    }

    private Instant resolveCutoff(String period, String since, boolean defaultToOneDay) {
        if (period != null && since != null) {
            throw new IllegalArgumentException("Parameters 'period' and 'since' are mutually exclusive");
        }
        if (since != null) {
            if (since.isBlank()) {
                throw new IllegalArgumentException("Invalid 'since' timestamp. Expected ISO-8601 format");
            }
            try {
                return Instant.parse(since);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Invalid 'since' timestamp '" + since + "'. Expected ISO-8601 format");
            }
        }
        if (period != null) {
            if (ALL_TIME_PERIOD.equals(period)) {
                return null;
            }
            Duration duration = PERIOD_DURATIONS.get(period);
            if (duration == null) {
                throw new IllegalArgumentException(
                        "Invalid period '" + period + "'. Allowed values: 1h, 1d, 10d, 30d, all");
            }
            return Instant.now().minus(duration);
        }
        if (defaultToOneDay) {
            return Instant.now().minus(PERIOD_DURATIONS.get(DEFAULT_DASHBOARD_PERIOD));
        }
        return null;
    }

    /**
     * Returns a single persisted telemetry event by its unique eventId.
     */
    public TelemetryEvent getEventById(String eventId) {
        log.info("Fetching persisted telemetry event eventId={}", eventId);
        return eventStore.findById(eventId)
                .orElseThrow(() -> new EventNotFoundException(eventId));
    }

    private Span startCustomSpan(TelemetryEvent event) {
        try {
            Span span = tracer.nextSpan().name(SPAN_NAME);
            span.tag("telemetry.event.type", event.getEventType());
            span.tag("telemetry.source.service", event.getSourceService());
            span.tag("telemetry.severity", event.getSeverity().name());
            return span.start();
        } catch (RuntimeException ex) {
            log.warn("Failed to start custom telemetry span: {}", ex.getMessage());
            return null;
        }
    }

    private Tracer.SpanInScope openSpanScope(Span span) {
        if (span == null) {
            return null;
        }
        try {
            return tracer.withSpan(span);
        } catch (RuntimeException ex) {
            log.warn("Failed to bind span scope: {}", ex.getMessage());
            return null;
        }
    }

    private void endCustomSpan(Span span) {
        if (span == null) {
            return;
        }
        try {
            span.end();
        } catch (RuntimeException ex) {
            log.warn("Failed to end custom telemetry span: {}", ex.getMessage());
        }
    }

    private String resolveTraceId(Span span) {
        try {
            if (span != null && span.context() != null && span.context().traceId() != null) {
                return span.context().traceId();
            }
            Span current = tracer.currentSpan();
            if (current != null && current.context() != null && current.context().traceId() != null) {
                return current.context().traceId();
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to resolve traceId from span context: {}", ex.getMessage());
        }
        return FALLBACK_TRACE_ID;
    }
}
