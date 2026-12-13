package com.example.telemetry.service;

import com.example.telemetry.exception.EventNotFoundException;
import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.EventIngestionRequest;
import com.example.telemetry.model.EventIngestionResponse;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.store.EventStore;
import com.example.telemetry.store.InMemoryEventStore;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventIngestionServiceTest {

    private EventStore eventStore;
    private SimpleMeterRegistry meterRegistry;
    private TelemetryMetricsRecorder metricsRecorder;

    @Mock
    private Tracer tracer;

    @Mock
    private Span span;

    @Mock
    private TraceContext traceContext;

    @Mock
    private Tracer.SpanInScope spanInScope;

    private EventIngestionService service;

    @BeforeEach
    void setUp() {
        eventStore = new InMemoryEventStore();
        meterRegistry = new SimpleMeterRegistry();
        metricsRecorder = new TelemetryMetricsRecorder(meterRegistry);
        service = new EventIngestionService(eventStore, metricsRecorder, tracer);
    }

    @Test
    void ingestExecutesInsideCustomSpanAndRecordsMetrics() {
        when(tracer.nextSpan()).thenReturn(span);
        when(span.name(anyString())).thenReturn(span);
        when(span.start()).thenReturn(span);
        when(tracer.withSpan(span)).thenReturn(spanInScope);
        when(span.context()).thenReturn(traceContext);
        when(traceContext.traceId()).thenReturn("4bf92f3577b34da6a3ce929d0e0e4736");

        EventIngestionRequest request = EventIngestionRequest.builder()
                .eventType("ORDER_CREATED")
                .sourceService("order-service")
                .severity(Severity.INFO)
                .durationMs(25L)
                .metadata(Map.of("orderId", "ord-1"))
                .build();

        EventIngestionResponse response = service.ingest(request);

        assertThat(response.getEventId()).isNotBlank();
        assertThat(response.getTraceId()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(response.getStatus()).isEqualTo("ACCEPTED");
        assertThat(response.getRecordedAt()).isNotNull();

        verify(span).name("telemetry.event.ingest");
        verify(span).start();
        verify(span).end();

        assertThat(eventStore.getTotalEvents()).isEqualTo(1L);
        assertThat(meterRegistry.get(TelemetryMetricsRecorder.METRIC_EVENTS_INGESTED)
                .tag("eventType", "ORDER_CREATED")
                .tag("sourceService", "order-service")
                .tag("severity", "INFO")
                .counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.get(TelemetryMetricsRecorder.METRIC_PROCESSING_DURATION)
                .timer().count()).isEqualTo(1L);
    }

    @Test
    void ingestSucceedsEvenWhenTracerFails() {
        when(tracer.nextSpan()).thenThrow(new RuntimeException("Tracer unavailable"));

        EventIngestionRequest request = EventIngestionRequest.builder()
                .eventType("HEALTH_PING")
                .sourceService("edge-gateway")
                .severity(Severity.WARN)
                .build();

        EventIngestionResponse response = service.ingest(request);

        assertThat(response.getEventId()).isNotBlank();
        assertThat(response.getTraceId()).isEqualTo("no-trace");
        assertThat(response.getStatus()).isEqualTo("ACCEPTED");
        assertThat(eventStore.getTotalEvents()).isEqualTo(1L);
    }

    @Test
    void getEventsAndGetEventByIdReturnPersistedEventsAndValidateInputs() {
        when(tracer.nextSpan()).thenReturn(span);
        when(span.name(anyString())).thenReturn(span);
        when(span.start()).thenReturn(span);
        when(tracer.withSpan(span)).thenReturn(spanInScope);
        when(span.context()).thenReturn(traceContext);
        when(traceContext.traceId()).thenReturn("trace-abc");

        EventIngestionResponse first = service.ingest(EventIngestionRequest.builder()
                .eventType("ORDER_CREATED")
                .sourceService("order-service")
                .severity(Severity.INFO)
                .metadata(Map.of("message", "Order created"))
                .build());
        EventIngestionResponse second = service.ingest(EventIngestionRequest.builder()
                .eventType("PAYMENT_FAILED")
                .sourceService("payment-service")
                .severity(Severity.ERROR)
                .metadata(Map.of("message", "Card declined"))
                .build());

        assertThat(service.getEvents(null))
                .extracting(TelemetryEvent::getEventId)
                .containsExactly(first.getEventId(), second.getEventId());
        assertThat(service.getEvents("PAYMENT_FAILED"))
                .singleElement()
                .satisfies(e -> assertThat(e.getMetadata()).containsEntry("message", "Card declined"));
        assertThat(service.getEventById(first.getEventId()).getEventType()).isEqualTo("ORDER_CREATED");

        assertThatThrownBy(() -> service.getEvents("   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eventType");
        assertThatThrownBy(() -> service.getEventById("missing-id"))
                .isInstanceOf(EventNotFoundException.class)
                .hasMessageContaining("missing-id");
    }

    @Test
    void getEventsAndDashboardValidatePeriodSinceAndPage() {
        DashboardResponse defaultDashboard = service.getDashboard(null, null, 0);
        assertThat(defaultDashboard.getPeriod()).isEqualTo("1d");
        assertThat(defaultDashboard.getSince()).isNotNull();
        assertThat(defaultDashboard.getErrors().getSize()).isEqualTo(5);

        DashboardResponse customSince = service.getDashboard(null, "2026-12-01T00:00:00Z", 0);
        assertThat(customSince.getPeriod()).isEqualTo("custom");

        assertThat(service.getEvents(null, "1h", null)).isEmpty();
        assertThat(service.getEvents(null, "10d", null)).isEmpty();
        assertThat(service.getEvents(null, "30d", null)).isEmpty();
        assertThat(service.getEvents(null, "all", null)).isEmpty();

        DashboardResponse allTimeDashboard = service.getDashboard("all", null, 0);
        assertThat(allTimeDashboard.getPeriod()).isEqualTo("all");
        assertThat(allTimeDashboard.getSince()).isNull();

        assertThatThrownBy(() -> service.getDashboard("7d", null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid period");
        assertThatThrownBy(() -> service.getDashboard("1d", "2026-12-01T00:00:00Z", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mutually exclusive");
        assertThatThrownBy(() -> service.getDashboard("all", "2026-12-01T00:00:00Z", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mutually exclusive");
        assertThatThrownBy(() -> service.getDashboard(null, "not-a-timestamp", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid 'since'");
        assertThatThrownBy(() -> service.getDashboard("1d", null, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("page");
    }
}
