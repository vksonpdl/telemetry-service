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
    String UNSPECIFIED_FEATURE = "Unspecified";
    String FEATURE_STATUS_COMPLETED = "Completed";
    String FEATURE_STATUS_IN_PROGRESS = "In Progress";
    String IMPLEMENT_EVENT_TYPE = "SPECKIT_IMPLEMENT";
    int DASHBOARD_TOP_LIMIT = 5;
    int ERROR_PAGE_SIZE = 5;
    int FEATURE_PAGE_SIZE = 5;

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
     * Computes the aggregated dashboard projection (top 5 users, 5-item paginated error log,
     * and 10-item paginated feature execution summary) within the given time window.
     */
    default DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page) {
        return getDashboardSummary(since, periodLabel, page, 0);
    }

    /**
     * Computes the aggregated dashboard projection within the given time window with independent
     * pagination for errors and feature execution summaries.
     */
    DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page, int featurePage);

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
