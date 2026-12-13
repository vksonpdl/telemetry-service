package com.example.telemetry.store;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.ErrorPageResponse;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.model.TopUserCount;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.LongAdder;

/**
 * Thread-safe in-memory store for persisting and aggregating ingested telemetry events.
 */
@Component
@ConditionalOnProperty(name = "telemetry.store.type", havingValue = "in-memory")
public class InMemoryEventStore implements EventStore {

    public static final String ANONYMOUS_USER = "Anonymous / Unknown";
    public static final int DASHBOARD_TOP_LIMIT = 5;
    public static final int ERROR_PAGE_SIZE = 5;

    private final LongAdder totalEvents = new LongAdder();
    private final ConcurrentHashMap<String, ConcurrentHashMap<Severity, LongAdder>> countsByTypeAndSeverity =
            new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<TelemetryEvent> events = new ConcurrentLinkedDeque<>();
    private final ConcurrentHashMap<String, TelemetryEvent> eventsById = new ConcurrentHashMap<>();

    /**
     * Records a validated telemetry event atomically into the in-memory store.
     */
    public void record(TelemetryEvent event) {
        events.addLast(event);
        eventsById.put(event.getEventId(), event);
        totalEvents.increment();
        countsByTypeAndSeverity
                .computeIfAbsent(event.getEventType(), key -> new ConcurrentHashMap<>())
                .computeIfAbsent(event.getSeverity(), key -> new LongAdder())
                .increment();
    }

    /**
     * Returns an immutable chronological snapshot of all persisted telemetry events.
     */
    public List<TelemetryEvent> getAllEvents() {
        return List.copyOf(events);
    }

    /**
     * Returns an immutable chronological snapshot of persisted telemetry events matching the given eventType.
     */
    public List<TelemetryEvent> getEventsByType(String eventType) {
        return events.stream()
                .filter(event -> eventType.equals(event.getEventType()))
                .toList();
    }

    /**
     * Returns persisted telemetry events optionally filtered by an inclusive lower-bound timestamp,
     * exact eventType, and metadata containment key-value pairs.
     */
    @Override
    public List<TelemetryEvent> getEventsSince(Instant since, String eventType, Map<String, String> metadataFilter) {
        return events.stream()
                .filter(event -> since == null || !event.getRecordedAt().isBefore(since))
                .filter(event -> eventType == null || eventType.equals(event.getEventType()))
                .filter(event -> matchesMetadata(event.getMetadata(), metadataFilter))
                .toList();
    }

    private boolean matchesMetadata(Map<String, Object> metadata, Map<String, String> metadataFilter) {
        if (metadataFilter == null || metadataFilter.isEmpty()) {
            return true;
        }
        if (metadata == null || metadata.isEmpty()) {
            return false;
        }
        for (Map.Entry<String, String> entry : metadataFilter.entrySet()) {
            Object actual = metadata.get(entry.getKey());
            if (actual == null || !entry.getValue().equals(String.valueOf(actual))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Computes the aggregated dashboard projection (top 5 users, top 5 slowest operations,
     * and 5-item paginated error log) in a single pass over events within the given time window.
     */
    public DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page) {
        Map<String, Long> userCounts = new HashMap<>();
        List<TelemetryEvent> withDuration = new ArrayList<>();
        List<TelemetryEvent> errorEvents = new ArrayList<>();

        for (TelemetryEvent event : events) {
            if (since != null && event.getRecordedAt().isBefore(since)) {
                continue;
            }
            String user = resolveUser(event.getMetadata());
            userCounts.merge(user, 1L, Long::sum);

            if (event.getDurationMs() != null) {
                withDuration.add(event);
            }
            if (event.getSeverity() == Severity.ERROR) {
                errorEvents.add(event);
            }
        }

        List<TopUserCount> topUsers = userCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(DASHBOARD_TOP_LIMIT)
                .map(entry -> TopUserCount.builder()
                        .user(entry.getKey())
                        .count(entry.getValue())
                        .build())
                .toList();

        List<TelemetryEvent> slowestEvents = withDuration.stream()
                .sorted(Comparator.comparing(TelemetryEvent::getDurationMs, Comparator.reverseOrder())
                        .thenComparing(TelemetryEvent::getRecordedAt, Comparator.reverseOrder()))
                .limit(DASHBOARD_TOP_LIMIT)
                .toList();

        errorEvents.sort(Comparator.comparing(TelemetryEvent::getRecordedAt, Comparator.reverseOrder()));
        long totalElements = errorEvents.size();
        int totalPages = (int) Math.ceil((double) totalElements / ERROR_PAGE_SIZE);
        int fromIndex = Math.min(page * ERROR_PAGE_SIZE, errorEvents.size());
        int toIndex = Math.min(fromIndex + ERROR_PAGE_SIZE, errorEvents.size());
        List<TelemetryEvent> errorPageContent = List.copyOf(errorEvents.subList(fromIndex, toIndex));

        return DashboardResponse.builder()
                .period(periodLabel)
                .since(since)
                .generatedAt(Instant.now())
                .topUsers(topUsers)
                .slowestEvents(slowestEvents)
                .errors(ErrorPageResponse.builder()
                        .content(errorPageContent)
                        .page(page)
                        .size(ERROR_PAGE_SIZE)
                        .totalElements(totalElements)
                        .totalPages(totalPages)
                        .build())
                .build();
    }

    private String resolveUser(Map<String, Object> metadata) {
        if (metadata == null) {
            return ANONYMOUS_USER;
        }
        Object rawUser = metadata.get("user");
        if (rawUser == null) {
            return ANONYMOUS_USER;
        }
        String user = String.valueOf(rawUser).trim();
        return user.isEmpty() ? ANONYMOUS_USER : user;
    }

    /**
     * Finds a persisted telemetry event by its unique eventId.
     */
    public Optional<TelemetryEvent> findById(String eventId) {
        return Optional.ofNullable(eventsById.get(eventId));
    }

    /**
     * Returns the total number of ingested events.
     */
    public long getTotalEvents() {
        return totalEvents.sum();
    }

    /**
     * Returns a point-in-time immutable snapshot of event counts grouped by eventType and severity.
     */
    public Map<String, Map<Severity, Long>> getSummarySnapshot() {
        Map<String, Map<Severity, Long>> snapshot = new LinkedHashMap<>();
        countsByTypeAndSeverity.forEach((eventType, severityMap) -> {
            Map<Severity, Long> severitySnapshot = new EnumMap<>(Severity.class);
            severityMap.forEach((severity, adder) -> severitySnapshot.put(severity, adder.sum()));
            snapshot.put(eventType, Collections.unmodifiableMap(severitySnapshot));
        });
        return Collections.unmodifiableMap(snapshot);
    }
}
