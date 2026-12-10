package com.example.telemetry.store;

import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryEventStoreTest {

    @Test
    void emptyStoreReturnsZeroTotalAndEmptyMap() {
        InMemoryEventStore store = new InMemoryEventStore();

        assertThat(store.getTotalEvents()).isZero();
        assertThat(store.getSummarySnapshot()).isEmpty();
        assertThat(store.getAllEvents()).isEmpty();
        assertThat(store.getEventsByType("USER_LOGIN")).isEmpty();
        assertThat(store.findById("missing-id")).isEmpty();
    }

    @Test
    void recordsAndRetrievesFullEventsInChronologicalOrderByTypeAndId() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant t1 = Instant.parse("2026-12-10T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-10T10:00:01Z");
        TelemetryEvent first = TelemetryEvent.builder()
                .eventId("evt-1")
                .eventType("ORDER_CREATED")
                .sourceService("order-service")
                .severity(Severity.INFO)
                .durationMs(42L)
                .metadata(Map.of("message", "Order 1 created"))
                .traceId("trace-1")
                .recordedAt(t1)
                .build();
        TelemetryEvent second = TelemetryEvent.builder()
                .eventId("evt-2")
                .eventType("PAYMENT_FAILED")
                .sourceService("payment-service")
                .severity(Severity.ERROR)
                .metadata(Map.of("message", "Gateway timeout"))
                .traceId("trace-2")
                .recordedAt(t2)
                .build();

        store.record(first);
        store.record(second);

        assertThat(store.getAllEvents()).containsExactly(first, second);
        assertThat(store.getEventsByType("ORDER_CREATED")).containsExactly(first);
        assertThat(store.getEventsByType("PAYMENT_FAILED")).containsExactly(second);
        assertThat(store.getEventsByType("UNKNOWN")).isEmpty();
        assertThat(store.findById("evt-2")).contains(second);
        assertThat(store.findById("evt-999")).isEmpty();
    }

    @Test
    void concurrentRecordingsProduceExactAggregatedCounts() throws Exception {
        InMemoryEventStore store = new InMemoryEventStore();
        int threads = 8;
        int eventsPerThread = 250;
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int threadIndex = t;
            tasks.add(() -> {
                for (int i = 0; i < eventsPerThread; i++) {
                    Severity severity = (i % 2 == 0) ? Severity.INFO : Severity.ERROR;
                    String eventType = (threadIndex % 2 == 0) ? "USER_LOGIN" : "PAYMENT_FAILED";
                    store.record(TelemetryEvent.builder()
                            .eventId(UUID.randomUUID().toString())
                            .eventType(eventType)
                            .sourceService("test-service")
                            .severity(severity)
                            .traceId("trace-123")
                            .recordedAt(Instant.now())
                            .build());
                }
                return null;
            });
        }

        List<Future<Void>> futures = executor.invokeAll(tasks);
        for (Future<Void> future : futures) {
            future.get();
        }
        executor.shutdown();

        long expectedTotal = (long) threads * eventsPerThread;
        assertThat(store.getTotalEvents()).isEqualTo(expectedTotal);

        Map<String, Map<Severity, Long>> summary = store.getSummarySnapshot();
        assertThat(summary).containsKeys("USER_LOGIN", "PAYMENT_FAILED");
        assertThat(summary.get("USER_LOGIN").get(Severity.INFO)).isEqualTo(500L);
        assertThat(summary.get("USER_LOGIN").get(Severity.ERROR)).isEqualTo(500L);
        assertThat(summary.get("PAYMENT_FAILED").get(Severity.INFO)).isEqualTo(500L);
        assertThat(summary.get("PAYMENT_FAILED").get(Severity.ERROR)).isEqualTo(500L);
        assertThat(store.getAllEvents()).hasSize((int) expectedTotal);
        assertThat(store.getEventsByType("USER_LOGIN")).hasSize(1000);
        assertThat(store.getEventsByType("PAYMENT_FAILED")).hasSize(1000);
    }
}
