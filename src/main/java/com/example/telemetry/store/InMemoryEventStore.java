package com.example.telemetry.store;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.ErrorPageResponse;
import com.example.telemetry.model.FeatureExecutionSummary;
import com.example.telemetry.model.FeatureSummaryPageResponse;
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
import java.util.Set;
import java.util.TreeSet;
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
     * Computes the aggregated dashboard projection (top 5 users, 5-item paginated error log,
     * and 10-item paginated feature execution summary) in a single pass
     * over events within the given time window.
     */
    @Override
    public DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page, int featurePage) {
        Map<String, Long> userCounts = new HashMap<>();
        List<TelemetryEvent> errorEvents = new ArrayList<>();
        Map<String, FeatureAccumulator> featureGroups = new HashMap<>();

        for (TelemetryEvent event : events) {
            if (since != null && event.getRecordedAt().isBefore(since)) {
                continue;
            }
            String user = resolveUser(event.getMetadata());
            userCounts.merge(user, 1L, Long::sum);

            if (event.getSeverity() == Severity.ERROR) {
                errorEvents.add(event);
            }

            String feature = resolveMetadataField(event.getMetadata(), "feature", UNSPECIFIED_FEATURE);
            featureGroups.computeIfAbsent(feature, FeatureAccumulator::new).accept(event);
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

        errorEvents.sort(Comparator.comparing(TelemetryEvent::getRecordedAt, Comparator.reverseOrder()));
        long totalElements = errorEvents.size();
        int totalPages = (int) Math.ceil((double) totalElements / ERROR_PAGE_SIZE);
        int fromIndex = Math.min(page * ERROR_PAGE_SIZE, errorEvents.size());
        int toIndex = Math.min(fromIndex + ERROR_PAGE_SIZE, errorEvents.size());
        List<TelemetryEvent> errorPageContent = List.copyOf(errorEvents.subList(fromIndex, toIndex));

        List<FeatureExecutionSummary> allFeatures = featureGroups.values().stream()
                .map(FeatureAccumulator::toSummary)
                .sorted(Comparator.comparing(FeatureExecutionSummary::getLastExecution, Comparator.reverseOrder())
                        .thenComparing(FeatureExecutionSummary::getFeature))
                .toList();
        long totalFeatures = allFeatures.size();
        int featureTotalPages = (int) Math.ceil((double) totalFeatures / FEATURE_PAGE_SIZE);
        int featureFromIndex = Math.min(featurePage * FEATURE_PAGE_SIZE, allFeatures.size());
        int featureToIndex = Math.min(featureFromIndex + FEATURE_PAGE_SIZE, allFeatures.size());
        List<FeatureExecutionSummary> featurePageContent = List.copyOf(
                allFeatures.subList(featureFromIndex, featureToIndex));

        return DashboardResponse.builder()
                .period(periodLabel)
                .since(since)
                .generatedAt(Instant.now())
                .topUsers(topUsers)
                .errors(ErrorPageResponse.builder()
                        .content(errorPageContent)
                        .page(page)
                        .size(ERROR_PAGE_SIZE)
                        .totalElements(totalElements)
                        .totalPages(totalPages)
                        .build())
                .features(FeatureSummaryPageResponse.builder()
                        .content(featurePageContent)
                        .page(featurePage)
                        .size(FEATURE_PAGE_SIZE)
                        .totalElements(totalFeatures)
                        .totalPages(featureTotalPages)
                        .build())
                .build();
    }

    private String resolveUser(Map<String, Object> metadata) {
        return resolveMetadataField(metadata, "user", ANONYMOUS_USER);
    }

    private String resolveMetadataField(Map<String, Object> metadata, String key, String fallback) {
        if (metadata == null) {
            return fallback;
        }
        Object raw = metadata.get(key);
        if (raw == null) {
            return fallback;
        }
        String value = String.valueOf(raw).trim();
        return value.isEmpty() ? fallback : value;
    }

    private static boolean isImplementInfo(TelemetryEvent event) {
        return IMPLEMENT_EVENT_TYPE.equals(event.getEventType()) && event.getSeverity() == Severity.INFO;
    }

    private static final class FeatureAccumulator {
        private final String feature;
        private final Set<String> users = new TreeSet<>();
        private final Set<String> agents = new TreeSet<>();
        private long totalDurationMs;
        private long commandCount;
        private Instant lastExecution;
        private boolean latestCompleted;

        private FeatureAccumulator(String feature) {
            this.feature = feature;
        }

        private void accept(TelemetryEvent event) {
            addNonBlank(event.getMetadata(), "user", users);
            addNonBlank(event.getMetadata(), "agent", agents);
            if (event.getDurationMs() != null) {
                totalDurationMs += event.getDurationMs();
            }
            commandCount++;
            Instant recordedAt = event.getRecordedAt();
            if (lastExecution == null || recordedAt.isAfter(lastExecution)) {
                lastExecution = recordedAt;
                latestCompleted = isImplementInfo(event);
            } else if (recordedAt.equals(lastExecution) && isImplementInfo(event)) {
                latestCompleted = true;
            }
        }

        private void addNonBlank(Map<String, Object> metadata, String key, Set<String> target) {
            if (metadata == null) {
                return;
            }
            Object raw = metadata.get(key);
            if (raw != null) {
                String trimmed = String.valueOf(raw).trim();
                if (!trimmed.isEmpty()) {
                    target.add(trimmed);
                }
            }
        }

        private FeatureExecutionSummary toSummary() {
            return FeatureExecutionSummary.builder()
                    .feature(feature)
                    .users(List.copyOf(users))
                    .agents(List.copyOf(agents))
                    .status(latestCompleted ? FEATURE_STATUS_COMPLETED : FEATURE_STATUS_IN_PROGRESS)
                    .totalDurationMs(totalDurationMs)
                    .commandCount(commandCount)
                    .lastExecution(lastExecution)
                    .build();
        }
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
