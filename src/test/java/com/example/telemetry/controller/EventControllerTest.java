package com.example.telemetry.controller;

import com.example.telemetry.exception.GlobalExceptionHandler;
import com.example.telemetry.exception.IngestionQueueFullException;
import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.ErrorPageResponse;
import com.example.telemetry.model.FeatureExecutionSummary;
import com.example.telemetry.model.FeatureSummaryPageResponse;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @Test
    void getDashboardSupportsFeaturePageAndRejectsNegativeFeaturePage() throws Exception {
        DashboardResponse response = DashboardResponse.builder()
                .period("1d")
                .generatedAt(Instant.parse("2026-12-13T10:00:00Z"))
                .topUsers(List.of())
                .errors(ErrorPageResponse.builder()
                        .content(List.of())
                        .page(0)
                        .size(5)
                        .totalElements(0)
                        .totalPages(0)
                        .build())
                .features(FeatureSummaryPageResponse.builder()
                        .content(List.of(FeatureExecutionSummary.builder()
                                .feature("008-dashboard-features-table")
                                .users(List.of("alice"))
                                .agents(List.of("agy"))
                                .status("Completed")
                                .totalDurationMs(1200L)
                                .commandCount(3L)
                                .lastExecution(Instant.parse("2026-12-13T09:55:00Z"))
                                .build()))
                        .page(1)
                        .size(5)
                        .totalElements(6)
                        .totalPages(2)
                        .build())
                .build();

        when(eventIngestionService.getDashboard("1d", null, 0, 1)).thenReturn(response);

        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("period", "1d")
                        .param("featurePage", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slowestEvents").doesNotExist())
                .andExpect(jsonPath("$.features.page").value(1))
                .andExpect(jsonPath("$.features.totalElements").value(6))
                .andExpect(jsonPath("$.features.totalPages").value(2))
                .andExpect(jsonPath("$.features.content[0].feature").value("008-dashboard-features-table"))
                .andExpect(jsonPath("$.features.content[0].status").value("Completed"));

        when(eventIngestionService.getDashboard("1d", null, 0, -1))
                .thenThrow(new IllegalArgumentException("Parameter 'featurePage' must be >= 0"));

        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("period", "1d")
                        .param("featurePage", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage").value("Parameter 'featurePage' must be >= 0"));
    }

    @Test
    void postInvalidPayloadsRejectSynchronouslyWithoutCallingService() throws Exception {
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceService\":\"auth\",\"severity\":\"INFO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"LOGIN\",\"sourceService\":\"auth\",\"severity\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_SEVERITY"));

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{malformed"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_JSON"));

        verifyNoInteractions(eventIngestionService);
    }

    @Test
    void postReturns503QueueFullWhenIngestionQueueIsSaturated() throws Exception {
        when(eventIngestionService.ingest(any()))
                .thenThrow(new IngestionQueueFullException("Event ingestion queue is full; please retry later", null));

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"LOGIN\",\"sourceService\":\"auth\",\"severity\":\"INFO\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("QUEUE_FULL"))
                .andExpect(jsonPath("$.errorMessage").value("Event ingestion queue is full; please retry later"));

        assertThat(meterRegistry.get(TelemetryMetricsRecorder.METRIC_EVENTS_ERRORS)
                .tag("errorCode", "QUEUE_FULL")
                .counter().count()).isEqualTo(1.0);
    }
}
