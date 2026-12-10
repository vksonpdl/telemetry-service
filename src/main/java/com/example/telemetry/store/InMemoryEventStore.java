package com.example.telemetry.store;

import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.EnumMap;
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
public class InMemoryEventStore {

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
