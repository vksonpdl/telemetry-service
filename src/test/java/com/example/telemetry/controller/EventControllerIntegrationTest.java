package com.example.telemetry.controller;

import com.example.telemetry.store.EventStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@AutoConfigureObservability
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class EventControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventStore eventStore;

    private void awaitEventCount(long expected) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(3));
        while (eventStore.getTotalEvents() < expected && Instant.now().isBefore(deadline)) {
            Thread.sleep(20);
        }
        assertThat(eventStore.getTotalEvents()).isEqualTo(expected);
    }

    @Test
    void postValidEventReturns202AndUpdatesSummaryAndMetrics(CapturedOutput output) throws Exception {
        String payload = """
                {
                  "eventType": "USER_LOGIN",
                  "sourceService": "auth-service",
                  "severity": "INFO",
                  "durationMs": 42,
                  "metadata": {"region": "us-east-1"}
                }
                """;

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.eventId", notNullValue()))
                .andExpect(jsonPath("$.traceId", notNullValue()))
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.recordedAt", notNullValue()));

        awaitEventCount(1);

        mockMvc.perform(get("/api/v1/events/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(1))
                .andExpect(jsonPath("$.byEventType.USER_LOGIN.INFO").value(1));

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("telemetry_events_ingested_total")))
                .andExpect(content().string(containsString("telemetry_event_processing_duration")))
                .andExpect(content().string(containsString("telemetry_api_request_duration")))
                .andExpect(content().string(containsString("telemetry_api_requests_total")));

        assertThat(output.getOut()).contains("traceId").contains("spanId");
    }

    @Test
    void postEventWithoutOptionalFieldsReturns202() throws Exception {
        String payload = """
                {
                  "eventType": "CACHE_MISS",
                  "sourceService": "catalog-service",
                  "severity": "WARN"
                }
                """;

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    void emptySummaryReturnsZeroTotal() throws Exception {
        mockMvc.perform(get("/api/v1/events/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(0))
                .andExpect(jsonPath("$.byEventType").isMap());
    }

    @Test
    void invalidPayloadsReturn400WithStandardizedErrorAndIncrementErrorMetric() throws Exception {
        String missingFieldPayload = """
                {
                  "sourceService": "auth-service",
                  "severity": "INFO"
                }
                """;
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingFieldPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        String invalidSeverityPayload = """
                {
                  "eventType": "USER_LOGIN",
                  "sourceService": "auth-service",
                  "severity": "CRITICAL"
                }
                """;
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidSeverityPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_SEVERITY"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        String negativeDurationPayload = """
                {
                  "eventType": "USER_LOGIN",
                  "sourceService": "auth-service",
                  "severity": "ERROR",
                  "durationMs": -5
                }
                """;
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(negativeDurationPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_JSON"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("telemetry_events_errors_total")))
                .andExpect(content().string(containsString("errorCode=\"INVALID_SEVERITY\"")))
                .andExpect(content().string(containsString("errorCode=\"MALFORMED_JSON\"")))
                .andExpect(content().string(containsString("errorCode=\"VALIDATION_ERROR\"")));

        assertThat(eventStore.getTotalEvents()).isZero();
    }

    @Test
    void getEventsReturnsEmptyListWhenNoEventsStored() throws Exception {
        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getEventsSupportsFullListingFilteringBlankValidationAndLookupById(CapturedOutput output) throws Exception {
        String firstPayload = """
                {
                  "eventType": "ORDER_CREATED",
                  "sourceService": "order-service",
                  "severity": "INFO",
                  "durationMs": 42,
                  "metadata": {"message": "Order 1001 created", "orderId": "1001"}
                }
                """;
        String secondPayload = """
                {
                  "eventType": "PAYMENT_FAILED",
                  "sourceService": "payment-service",
                  "severity": "ERROR",
                  "metadata": {"message": "Gateway timeout"}
                }
                """;

        String firstResponse = mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstPayload))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String firstEventId = objectMapper.readTree(firstResponse).get("eventId").asText();

        String secondResponse = mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondPayload))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String secondEventId = objectMapper.readTree(secondResponse).get("eventId").asText();

        awaitEventCount(2);

        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].eventId").value(firstEventId))
                .andExpect(jsonPath("$[0].metadata.message").value("Order 1001 created"))
                .andExpect(jsonPath("$[1].eventId").value(secondEventId))
                .andExpect(jsonPath("$[1].metadata.message").value("Gateway timeout"));

        mockMvc.perform(get("/api/v1/events").param("eventType", "PAYMENT_FAILED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventId").value(secondEventId))
                .andExpect(jsonPath("$[0].eventType").value("PAYMENT_FAILED"));

        mockMvc.perform(get("/api/v1/events").param("eventType", "DOES_NOT_EXIST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/events").param("eventType", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        mockMvc.perform(get("/api/v1/events/{eventId}", firstEventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(firstEventId))
                .andExpect(jsonPath("$.sourceService").value("order-service"))
                .andExpect(jsonPath("$.metadata.orderId").value("1001"));

        mockMvc.perform(get("/api/v1/events/{eventId}", "unknown-event-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("EVENT_NOT_FOUND"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("endpoint=\"/api/v1/events\"")))
                .andExpect(content().string(containsString("endpoint=\"/api/v1/events/{eventId}\"")))
                .andExpect(content().string(containsString("errorCode=\"EVENT_NOT_FOUND\"")))
                .andExpect(content().string(containsString("errorCode=\"VALIDATION_ERROR\"")));

        assertThat(output.getOut()).contains("traceId").contains("spanId");
    }

    @Test
    void dashboardViewSupportsTimeWindowPaginationAndValidationErrors(CapturedOutput output) throws Exception {
        for (int i = 0; i < 7; i++) {
            String severity = (i < 6) ? "ERROR" : "INFO";
            String payload = """
                    {
                      "eventType": "speckit.plan.completed",
                      "sourceService": "speckit-cli",
                      "severity": "%s",
                      "durationMs": %d,
                      "metadata": {
                        "user": "user-%d@example.com",
                        "runtime": "powershell",
                        "feature": "004-telemetry-observability-dashboard",
                        "agent": "antigravity",
                        "repo": "telemetry-service",
                        "error": "Failure detail %d"
                      }
                    }
                    """.formatted(severity, 100 * (i + 1), i % 3, i);
            mockMvc.perform(post("/api/v1/events")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isAccepted());
        }

        awaitEventCount(7);

        // Dashboard mode page 0
        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("period", "1d")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("1d"))
                .andExpect(jsonPath("$.topUsers.length()").value(3))
                .andExpect(jsonPath("$.slowestEvents").doesNotExist())
                .andExpect(jsonPath("$.errors.size").value(5))
                .andExpect(jsonPath("$.errors.totalElements").value(6))
                .andExpect(jsonPath("$.errors.totalPages").value(2))
                .andExpect(jsonPath("$.errors.content.length()").value(5))
                .andExpect(jsonPath("$.features.size").value(5))
                .andExpect(jsonPath("$.features.totalElements").value(1))
                .andExpect(jsonPath("$.features.content[0].feature").value("004-telemetry-observability-dashboard"))
                .andExpect(jsonPath("$.features.content[0].status").value("In Progress"))
                .andExpect(jsonPath("$.features.content[0].totalDurationMs").value(2800))
                .andExpect(jsonPath("$.features.content[0].commandCount").value(7));

        // Dashboard mode page 1
        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("period", "1d")
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors.page").value(1))
                .andExpect(jsonPath("$.errors.content.length()").value(1));

        // Dashboard mode with period=all
        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("period", "all")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("all"))
                .andExpect(jsonPath("$.since").doesNotExist())
                .andExpect(jsonPath("$.topUsers.length()").value(3))
                .andExpect(jsonPath("$.slowestEvents").doesNotExist())
                .andExpect(jsonPath("$.errors.totalElements").value(6));

        // Backward-compatible list mode with period filter
        mockMvc.perform(get("/api/v1/events").param("period", "1h"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));

        mockMvc.perform(get("/api/v1/events").param("period", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));

        // Conflicting period=all and since returns standardized ErrorResponse
        mockMvc.perform(get("/api/v1/events")
                        .param("period", "all")
                        .param("since", "2026-12-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        // Invalid query parameters return standardized ErrorResponse
        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("period", "7d"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errorMessage", notNullValue()));

        mockMvc.perform(get("/api/v1/events")
                        .param("view", "unknown"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/events")
                        .param("view", "dashboard")
                        .param("page", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // Static SPA hosted at root / (forwards to /index.html)
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Spec Kit Telemetry Observability")))
                .andExpect(content().string(containsString("Feature Execution Summary")))
                .andExpect(content().string(containsString("<option value=\"all\">All Time</option>")));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("errorCode=\"VALIDATION_ERROR\"")));

        assertThat(output.getOut()).contains("traceId").contains("spanId");
    }
}
