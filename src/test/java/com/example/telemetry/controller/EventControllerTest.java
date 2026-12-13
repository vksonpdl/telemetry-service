package com.example.telemetry.controller;

import com.example.telemetry.exception.GlobalExceptionHandler;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.service.EventIngestionService;
import com.example.telemetry.service.TelemetryMetricsRecorder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EventController.class)
@Import({GlobalExceptionHandler.class, EventControllerTest.MetricsTestConfig.class})
class EventControllerTest {

    @TestConfiguration
    static class MetricsTestConfig {
        @Bean
        SimpleMeterRegistry simpleMeterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        TelemetryMetricsRecorder telemetryMetricsRecorder(SimpleMeterRegistry registry) {
            return new TelemetryMetricsRecorder(registry);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SimpleMeterRegistry meterRegistry;

    @MockitoBean
    private EventIngestionService eventIngestionService;

    @Test
    void getEventsSupportsMetadataKeyValueFilter() throws Exception {
        TelemetryEvent event = TelemetryEvent.builder()
                .eventId("evt-1")
                .eventType("USER_LOGIN")
                .sourceService("auth-service")
                .severity(Severity.INFO)
                .durationMs(12L)
                .metadata(Map.of("user", "alice"))
                .traceId("trace-1")
                .recordedAt(Instant.parse("2026-12-12T10:00:00Z"))
                .build();

        when(eventIngestionService.getEvents(isNull(), isNull(), isNull(), eq("user=alice")))
                .thenReturn(List.of(event));

        mockMvc.perform(get("/api/v1/events").param("metadata", "user=alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventId").value("evt-1"))
                .andExpect(jsonPath("$[0].metadata.user").value("alice"));
    }

    @Test
    void getEventsRejectsMalformedMetadataFilterWith400ValidationError() throws Exception {
        when(eventIngestionService.getEvents(isNull(), isNull(), isNull(), eq("badformat")))
                .thenThrow(new IllegalArgumentException("Invalid metadata filter. Expected format: key=value"));

        mockMvc.perform(get("/api/v1/events").param("metadata", "badformat"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage").value("Invalid metadata filter. Expected format: key=value"));
    }

    @Test
    void dataAccessExceptionReturns503StorageUnavailableAndRecordsErrorMetric() throws Exception {
        when(eventIngestionService.getSummary())
                .thenThrow(new DataAccessResourceFailureException("Connection refused"));

        mockMvc.perform(get("/api/v1/events/summary"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("STORAGE_UNAVAILABLE"))
                .andExpect(jsonPath("$.errorMessage").value("Telemetry storage is temporarily unavailable"));

        assertThat(meterRegistry.get(TelemetryMetricsRecorder.METRIC_EVENTS_ERRORS)
                .tag("errorCode", "STORAGE_UNAVAILABLE")
                .counter().count()).isGreaterThanOrEqualTo(1.0);
    }
}
