package com.example.telemetry.store;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.FeatureExecutionSummary;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.model.TopUserCount;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PostgresEventStoreIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("telemetry")
            .withUsername("telemetry")
            .withPassword("telemetry");

    @DynamicPropertySource
    static void registerDatasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private EventStore eventStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanTable() {
        jdbcTemplate.execute("TRUNCATE TABLE telemetry_events");
    }

    @Test
    void usesPostgresEventStoreAsDefaultAndPersistsAcrossStoreReinstantiation() {
        assertThat(eventStore).isInstanceOf(PostgresEventStore.class);

        Instant recordedAt = Instant.parse("2026-12-12T10:15:30Z");
        TelemetryEvent event = TelemetryEvent.builder()
                .eventId("evt-persist-1")
                .eventType("USER_LOGIN")
                .sourceService("auth-service")
                .severity(Severity.INFO)
                .durationMs(42L)
                .metadata(Map.of("user", "alice", "region", "us-east"))
                .traceId("trace-123")
                .recordedAt(recordedAt)
                .build();

        eventStore.record(event);

        // Simulate a fresh application context / store instance reading the same PostgreSQL database
        PostgresEventStore freshStore = new PostgresEventStore(namedParameterJdbcTemplate, objectMapper);

        assertThat(freshStore.getTotalEvents()).isEqualTo(1L);
        assertThat(freshStore.findById("evt-persist-1")).contains(event);
        assertThat(freshStore.getAllEvents()).containsExactly(event);
        assertThat(freshStore.getSummarySnapshot())
                .containsEntry("USER_LOGIN", Map.of(Severity.INFO, 1L));
    }

    @Test
    void concurrentIngestionPersistsAllEventsWithConsistentCounts() throws Exception {
        int threads = 8;
        int perThread = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            Instant base = Instant.parse("2026-12-12T11:00:00Z");
            for (int t = 0; t < threads; t++) {
                int threadIdx = t;
                tasks.add(() -> {
                    for (int i = 0; i < perThread; i++) {
                        eventStore.record(TelemetryEvent.builder()
                                .eventId(UUID.randomUUID().toString())
                                .eventType(threadIdx % 2 == 0 ? "ORDER_CREATED" : "PAYMENT_FAILED")
                                .sourceService("worker-" + threadIdx)
                                .severity(threadIdx % 2 == 0 ? Severity.INFO : Severity.ERROR)
                                .durationMs((long) (i + 1))
                                .metadata(Map.of("worker", threadIdx))
                                .traceId("trace-" + threadIdx)
                                .recordedAt(base.plusMillis(threadIdx * 100L + i))
                                .build());
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> future : futures) {
                future.get();
            }
        } finally {
            pool.shutdown();
        }

        long expectedTotal = (long) threads * perThread;
        assertThat(eventStore.getTotalEvents()).isEqualTo(expectedTotal);
        Map<String, Map<Severity, Long>> summary = eventStore.getSummarySnapshot();
        assertThat(summary.get("ORDER_CREATED").get(Severity.INFO)).isEqualTo(expectedTotal / 2);
        assertThat(summary.get("PAYMENT_FAILED").get(Severity.ERROR)).isEqualTo(expectedTotal / 2);
    }

    @Test
    void filtersByTypeSinceAndJsonbMetadataContainmentInChronologicalOrder() {
        Instant t1 = Instant.parse("2026-12-12T08:00:00Z");
        Instant t2 = Instant.parse("2026-12-12T09:00:00Z");
        Instant t3 = Instant.parse("2026-12-12T10:00:00Z");

        eventStore.record(event("e1", "USER_LOGIN", Severity.INFO, 10L, Map.of("user", "alice", "env", "prod"), t1));
        eventStore.record(event("e2", "USER_LOGIN", Severity.WARN, 20L, Map.of("user", "bob", "env", "prod"), t2));
        eventStore.record(event("e3", "ORDER_CREATED", Severity.INFO, 30L, Map.of("user", "alice", "env", "staging"), t3));

        assertThat(eventStore.getEventsByType("USER_LOGIN"))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly("e1", "e2");

        assertThat(eventStore.getEventsSince(t2, "USER_LOGIN", null))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly("e2");

        assertThat(eventStore.getEventsSince(null, null, Map.of("user", "alice")))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly("e1", "e3");

        assertThat(eventStore.getEventsSince(t2, "ORDER_CREATED", Map.of("env", "staging")))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly("e3");
    }

    @Test
    void computesDashboardTopUsersSlowestEventsAndPaginatedErrors() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Instant old = now.minus(5, ChronoUnit.DAYS);

        // Outside window
        eventStore.record(event("old-err", "DB_ERR", Severity.ERROR, 999L, Map.of("user", "old-user"), old));

        // Anonymous / blank user variations
        eventStore.record(event("u1", "PING", Severity.INFO, 10L, Map.of(), now.minusSeconds(60)));
        eventStore.record(event("u2", "PING", Severity.INFO, 20L, Map.of("user", "   "), now.minusSeconds(50)));
        eventStore.record(event("u3", "PING", Severity.INFO, 500L, Map.of("user", "alice"), now.minusSeconds(40)));
        eventStore.record(event("u4", "PING", Severity.INFO, 400L, Map.of("user", "alice"), now.minusSeconds(30)));
        eventStore.record(event("u5", "PING", Severity.INFO, 300L, Map.of("user", "bob"), now.minusSeconds(20)));

        // 6 error events to test 5-item pagination + out-of-range page
        for (int i = 1; i <= 6; i++) {
            eventStore.record(event("err-" + i, "API_FAIL", Severity.ERROR, (long) (i * 50),
                    Map.of("user", "charlie"), now.minusSeconds(15 - i)));
        }

        DashboardResponse page0 = eventStore.getDashboardSummary(now.minus(1, ChronoUnit.DAYS), "1d", 0);
        assertThat(page0.getTopUsers()).extracting(TopUserCount::getUser)
                .containsExactly("charlie", EventStore.ANONYMOUS_USER, "alice", "bob");
        assertThat(page0.getErrors().getTotalElements()).isEqualTo(6L);
        assertThat(page0.getErrors().getTotalPages()).isEqualTo(2);
        assertThat(page0.getErrors().getContent()).extracting(TelemetryEvent::getEventId)
                .containsExactly("err-6", "err-5", "err-4", "err-3", "err-2");

        DashboardResponse page1 = eventStore.getDashboardSummary(now.minus(1, ChronoUnit.DAYS), "1d", 1);
        assertThat(page1.getErrors().getContent()).extracting(TelemetryEvent::getEventId)
                .containsExactly("err-1");

        DashboardResponse page2 = eventStore.getDashboardSummary(now.minus(1, ChronoUnit.DAYS), "1d", 2);
        assertThat(page2.getErrors().getContent()).isEmpty();
        assertThat(page2.getErrors().getTotalElements()).isEqualTo(6L);
    }

    @Test
    void allTimeDashboardAndListIncludeEventsOlderThan30Days() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Instant fortyFiveDaysAgo = now.minus(45, ChronoUnit.DAYS);

        eventStore.record(event("ancient-err", "DB_ERR", Severity.ERROR, 9500L,
                Map.of("user", "ancient-user"), fortyFiveDaysAgo));
        eventStore.record(event("recent-info", "PING", Severity.INFO, 150L,
                Map.of("user", "recent-user"), now.minusSeconds(30)));

        assertThat(eventStore.getEventsSince(null, null, null))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly("ancient-err", "recent-info");

        DashboardResponse allTime = eventStore.getDashboardSummary(null, "all", 0);
        assertThat(allTime.getPeriod()).isEqualTo("all");
        assertThat(allTime.getSince()).isNull();
        assertThat(allTime.getTopUsers()).extracting(TopUserCount::getUser)
                .containsExactlyInAnyOrder("ancient-user", "recent-user");
        assertThat(allTime.getErrors().getTotalElements()).isEqualTo(1L);
        assertThat(allTime.getErrors().getContent().get(0).getEventId()).isEqualTo("ancient-err");
    }

    @Test
    void featureSummaryGroupsAggregatesDerivesStatusAndPaginatesInPostgres() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        // Completed feature with 2 users, 2 agents, and one null durationMs
        eventStore.record(event("pg-f1-1", "SPECKIT_PLAN", Severity.INFO, 250L,
                Map.of("feature", "feat-one", "user", "bob", "agent", "copilot"), now.minusSeconds(100)));
        eventStore.record(event("pg-f1-2", "SPECKIT_IMPLEMENT", Severity.INFO, null,
                Map.of("feature", "feat-one", "user", "alice", "agent", "agy"), now.minusSeconds(5)));

        // Unspecified feature (blank metadata.feature)
        eventStore.record(event("pg-unspec", "SPECKIT_SPECIFY", Severity.INFO, 80L,
                Map.of("feature", "  ", "user", "dana"), now.minusSeconds(15)));

        // 4 more features -> 6 total -> 2 pages (5 + 1)
        for (int i = 2; i <= 5; i++) {
            eventStore.record(event("pg-f" + i, "SPECKIT_TASKS", Severity.INFO, 100L * i,
                    Map.of("feature", "feat-" + i, "user", "u" + i, "agent", "agy"), now.minusSeconds(20L + i)));
        }

        DashboardResponse page0 = eventStore.getDashboardSummary(now.minus(1, ChronoUnit.HOURS), "1h", 0, 0);
        assertThat(page0.getFeatures().getTotalElements()).isEqualTo(6L);
        assertThat(page0.getFeatures().getTotalPages()).isEqualTo(2);
        assertThat(page0.getFeatures().getContent()).hasSize(5);
        assertThat(page0.getFeatures().getContent())
                .extracting(FeatureExecutionSummary::getFeature)
                .containsExactly("feat-one", "Unspecified", "feat-2", "feat-3", "feat-4");

        FeatureExecutionSummary featOne = page0.getFeatures().getContent().get(0);
        assertThat(featOne.getUsers()).containsExactly("alice", "bob");
        assertThat(featOne.getAgents()).containsExactly("agy", "copilot");
        assertThat(featOne.getStatus()).isEqualTo("Completed");
        assertThat(featOne.getTotalDurationMs()).isEqualTo(250L);
        assertThat(featOne.getCommandCount()).isEqualTo(2L);

        FeatureExecutionSummary unspecified = page0.getFeatures().getContent().get(1);
        assertThat(unspecified.getStatus()).isEqualTo("In Progress");
        assertThat(unspecified.getAgents()).isEmpty();

        DashboardResponse page1 = eventStore.getDashboardSummary(now.minus(1, ChronoUnit.HOURS), "1h", 0, 1);
        assertThat(page1.getFeatures().getContent())
                .extracting(FeatureExecutionSummary::getFeature)
                .containsExactly("feat-5");
    }

    private TelemetryEvent event(String id, String type, Severity severity, Long durationMs,
                                 Map<String, Object> metadata, Instant recordedAt) {
        return TelemetryEvent.builder()
                .eventId(id)
                .eventType(type)
                .sourceService("test-service")
                .severity(severity)
                .durationMs(durationMs)
                .metadata(metadata)
                .traceId("trace-" + id)
                .recordedAt(recordedAt)
                .build();
    }
}
