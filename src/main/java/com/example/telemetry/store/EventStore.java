package com.example.telemetry.store;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persistence abstraction for storing, querying, and aggregating telemetry events.
 */
public interface EventStore {

    String ANONYMOUS_USER = "Anonymous / Unknown";
    int DASHBOARD_TOP_LIMIT = 5;
    int ERROR_PAGE_SIZE = 5;

    /**
     * Persists a validated telemetry event atomically.
     */
    void record(TelemetryEvent event);

    /**
     * Returns all persisted telemetry events in chronological order (recordedAt ascending).
     */
    List<TelemetryEvent> getAllEvents();

    /**
     * Returns persisted telemetry events matching the given eventType in chronological order.
     */
    List<TelemetryEvent> getEventsByType(String eventType);

    /**
     * Returns persisted telemetry events optionally filtered by an inclusive lower-bound timestamp and exact eventType.
     */
    default List<TelemetryEvent> getEventsSince(Instant since, String eventType) {
        return getEventsSince(since, eventType, null);
    }

    /**
     * Returns persisted telemetry events optionally filtered by an inclusive lower-bound timestamp,
     * exact eventType, and metadata containment key-value pairs.
     */
    List<TelemetryEvent> getEventsSince(Instant since, String eventType, Map<String, String> metadataFilter);

    /**
     * Computes the aggregated dashboard projection (top 5 users, top 5 slowest operations,
     * and 5-item paginated error log) within the given time window.
     */
    DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page);

    /**
     * Finds a persisted telemetry event by its unique eventId.
     */
    Optional<TelemetryEvent> findById(String eventId);

    /**
     * Returns the total number of ingested events.
     */
    long getTotalEvents();

    /**
     * Returns a point-in-time immutable snapshot of event counts grouped by eventType and severity.
     */
    Map<String, Map<Severity, Long>> getSummarySnapshot();
}
