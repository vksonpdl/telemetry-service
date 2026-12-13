package com.example.telemetry.store;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.FeatureExecutionSummary;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.model.TopUserCount;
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

    @Test
    void dashboardSummaryAggregatesTop5UsersSlowestOpsAndPaginatedErrors() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant now = Instant.now();

        // Older event outside 1h window
        store.record(TelemetryEvent.builder()
                .eventId("old-1")
                .eventType("SPEC_PLAN")
                .sourceService("speckit-cli")
                .severity(Severity.ERROR)
                .durationMs(9999L)
                .metadata(Map.of("user", "old-user"))
                .traceId("t-old")
                .recordedAt(now.minusSeconds(7200))
                .build());

        // 7 distinct users inside window (including null/blank -> Anonymous / Unknown)
        String[] users = {"u1", "u2", "u3", "u4", "u5", "u6"};
        for (int idx = 0; idx < users.length; idx++) {
            int count = 6 - idx;
            for (int c = 0; c < count; c++) {
                store.record(TelemetryEvent.builder()
                        .eventId("u-" + idx + "-" + c)
                        .eventType("SPEC_RUN")
                        .sourceService("speckit-cli")
                        .severity(Severity.INFO)
                        .durationMs(100L * (idx + 1) + c)
                        .metadata(Map.of("user", users[idx]))
                        .traceId("t-" + idx)
                        .recordedAt(now.minusSeconds(60 - c))
                        .build());
            }
        }
        // 4 anonymous events (2 null metadata, 2 blank user)
        for (int a = 0; a < 4; a++) {
            store.record(TelemetryEvent.builder()
                    .eventId("anon-" + a)
                    .eventType("SPEC_RUN")
                    .sourceService("speckit-cli")
                    .severity(Severity.INFO)
                    .metadata(a < 2 ? null : Map.of("user", "  "))
                    .traceId("t-anon")
                    .recordedAt(now.minusSeconds(10))
                    .build());
        }

        // 12 ERROR events inside window
        for (int e = 0; e < 12; e++) {
            store.record(TelemetryEvent.builder()
                    .eventId("err-" + e)
                    .eventType("HOOK_FAILED")
                    .sourceService("speckit-cli")
                    .severity(Severity.ERROR)
                    .metadata(Map.of("user", "u1", "error", "Failure " + e))
                    .traceId("t-err-" + e)
                    .recordedAt(now.minusSeconds(30 - e))
                    .build());
        }

        DashboardResponse page0 = store.getDashboardSummary(now.minusSeconds(3600), "1h", 0);
        assertThat(page0.getTopUsers()).hasSize(5);
        assertThat(page0.getTopUsers().get(0)).isEqualTo(TopUserCount.builder().user("u1").count(18L).build());
        assertThat(page0.getTopUsers())
                .extracting(TopUserCount::getUser)
                .containsExactly("u1", "u2", "Anonymous / Unknown", "u3", "u4");

        assertThat(page0.getErrors().getTotalElements()).isEqualTo(12L);
        assertThat(page0.getErrors().getTotalPages()).isEqualTo(3);
        assertThat(page0.getErrors().getSize()).isEqualTo(5);
        assertThat(page0.getErrors().getContent()).hasSize(5);
        assertThat(page0.getErrors().getContent().get(0).getEventId()).isEqualTo("err-11");

        DashboardResponse page2 = store.getDashboardSummary(now.minusSeconds(3600), "1h", 2);
        assertThat(page2.getErrors().getContent()).hasSize(2);
        assertThat(page2.getErrors().getContent().get(1).getEventId()).isEqualTo("err-0");
    }

    @Test
    void dashboardSummaryHandles50kEventsUnder300ms() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant now = Instant.now();
        for (int i = 0; i < 50_000; i++) {
            store.record(TelemetryEvent.builder()
                    .eventId("evt-" + i)
                    .eventType("SPEC_TASK")
                    .sourceService("speckit-cli")
                    .severity(i % 20 == 0 ? Severity.ERROR : Severity.INFO)
                    .durationMs((long) (i % 5000))
                    .metadata(Map.of("user", "user-" + (i % 15)))
                    .traceId("trace-" + i)
                    .recordedAt(now.minusSeconds(i % 86400))
                    .build());
        }

        long startNanos = System.nanoTime();
        DashboardResponse summary = store.getDashboardSummary(now.minusSeconds(86400), "1d", 0);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;

        assertThat(summary.getTopUsers()).hasSize(5);
        assertThat(summary.getErrors().getTotalElements()).isEqualTo(2500L);
        assertThat(elapsedMs).isLessThan(300L);
    }

    @Test
    void allTimeDashboardAndListIncludeEventsOlderThan30Days() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant now = Instant.now();

        store.record(TelemetryEvent.builder()
                .eventId("ancient-1")
                .eventType("SPEC_PLAN")
                .sourceService("speckit-cli")
                .severity(Severity.ERROR)
                .durationMs(8000L)
                .metadata(Map.of("user", "legacy-user"))
                .traceId("t-ancient")
                .recordedAt(now.minusSeconds(45L * 86400))
                .build());
        store.record(TelemetryEvent.builder()
                .eventId("recent-1")
                .eventType("SPEC_RUN")
                .sourceService("speckit-cli")
                .severity(Severity.INFO)
                .durationMs(120L)
                .metadata(Map.of("user", "active-user"))
                .traceId("t-recent")
                .recordedAt(now.minusSeconds(60))
                .build());

        assertThat(store.getEventsSince(null, null, null))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly("ancient-1", "recent-1");

        DashboardResponse allTime = store.getDashboardSummary(null, "all", 0);
        assertThat(allTime.getSince()).isNull();
        assertThat(allTime.getTopUsers()).extracting(TopUserCount::getUser)
                .containsExactlyInAnyOrder("legacy-user", "active-user");
        assertThat(allTime.getErrors().getTotalElements()).isEqualTo(1L);
        assertThat(allTime.getErrors().getContent().get(0).getEventId()).isEqualTo("ancient-1");
    }

    @Test
    void dashboardSummarizesAndPaginatesFeaturesByLastExecutionDescending() {
        InMemoryEventStore store = new InMemoryEventStore();
        Instant now = Instant.now();

        // Feature A: 2 events, latest is SPECKIT_IMPLEMENT + INFO -> Completed, users=[alice, bob], agents=[agy, copilot], duration=300+0=300
        store.record(TelemetryEvent.builder()
                .eventId("fa-1")
                .eventType("SPECKIT_SPECIFY")
                .sourceService("speckit-cli")
                .severity(Severity.INFO)
                .durationMs(300L)
                .metadata(Map.of("feature", "001-alpha", "user", "bob", "agent", "copilot"))
                .traceId("t-fa-1")
                .recordedAt(now.minusSeconds(120))
                .build());
        store.record(TelemetryEvent.builder()
                .eventId("fa-2")
                .eventType("SPECKIT_IMPLEMENT")
                .sourceService("speckit-cli")
                .severity(Severity.INFO)
                .durationMs(null)
                .metadata(Map.of("feature", "001-alpha", "user", "alice", "agent", "agy"))
                .traceId("t-fa-2")
                .recordedAt(now.minusSeconds(10))
                .build());

        // Feature B: latest is SPECKIT_IMPLEMENT + ERROR -> In Progress, tie-break check
        store.record(TelemetryEvent.builder()
                .eventId("fb-1")
                .eventType("SPECKIT_IMPLEMENT")
                .sourceService("speckit-cli")
                .severity(Severity.ERROR)
                .durationMs(450L)
                .metadata(Map.of("feature", "002-beta", "user", "charlie", "agent", "agy"))
                .traceId("t-fb-1")
                .recordedAt(now.minusSeconds(20))
                .build());

        // Feature missing metadata.feature -> grouped into "Unspecified"
        store.record(TelemetryEvent.builder()
                .eventId("fu-1")
                .eventType("SPECKIT_PLAN")
                .sourceService("speckit-cli")
                .severity(Severity.INFO)
                .durationMs(150L)
                .metadata(Map.of("user", "dana"))
                .traceId("t-fu-1")
                .recordedAt(now.minusSeconds(30))
                .build());

        // 4 more features so total = 7 features -> 2 pages (5 + 2)
        for (int i = 3; i <= 6; i++) {
            store.record(TelemetryEvent.builder()
                    .eventId("fx-" + i)
                    .eventType("SPECKIT_TASKS")
                    .sourceService("speckit-cli")
                    .severity(Severity.INFO)
                    .durationMs(100L * i)
                    .metadata(Map.of("feature", "00" + i + "-extra", "user", "user-" + i, "agent", "agy"))
                    .traceId("t-fx-" + i)
                    .recordedAt(now.minusSeconds(40L + i))
                    .build());
        }

        DashboardResponse page0 = store.getDashboardSummary(now.minusSeconds(3600), "1h", 0, 0);
        assertThat(page0.getFeatures().getTotalElements()).isEqualTo(7L);
        assertThat(page0.getFeatures().getTotalPages()).isEqualTo(2);
        assertThat(page0.getFeatures().getSize()).isEqualTo(5);
        assertThat(page0.getFeatures().getPage()).isEqualTo(0);
        assertThat(page0.getFeatures().getContent()).hasSize(5);
        assertThat(page0.getFeatures().getContent())
                .extracting(FeatureExecutionSummary::getFeature)
                .containsExactly("001-alpha", "002-beta", "Unspecified", "003-extra", "004-extra");

        FeatureExecutionSummary alpha = page0.getFeatures().getContent().get(0);
        assertThat(alpha.getUsers()).containsExactly("alice", "bob");
        assertThat(alpha.getAgents()).containsExactly("agy", "copilot");
        assertThat(alpha.getStatus()).isEqualTo("Completed");
        assertThat(alpha.getTotalDurationMs()).isEqualTo(300L);
        assertThat(alpha.getCommandCount()).isEqualTo(2L);

        FeatureExecutionSummary beta = page0.getFeatures().getContent().get(1);
        assertThat(beta.getStatus()).isEqualTo("In Progress");

        FeatureExecutionSummary unspecified = page0.getFeatures().getContent().get(2);
        assertThat(unspecified.getAgents()).isEmpty();
        assertThat(unspecified.getStatus()).isEqualTo("In Progress");

        DashboardResponse page1 = store.getDashboardSummary(now.minusSeconds(3600), "1h", 0, 1);
        assertThat(page1.getFeatures().getPage()).isEqualTo(1);
        assertThat(page1.getFeatures().getContent())
                .extracting(FeatureExecutionSummary::getFeature)
                .containsExactly("005-extra", "006-extra");
    }
}
