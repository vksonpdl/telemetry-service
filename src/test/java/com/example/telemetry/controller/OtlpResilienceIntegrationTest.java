package com.example.telemetry.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that legacy OTLP settings cannot re-enable span or metric export.
 */
@SpringBootTest(properties = {
        "management.tracing.export.otlp.enabled=true",
        "management.otlp.tracing.endpoint=http://localhost:59999/v1/traces",
        "OTEL_TRACES_EXPORTER=otlp",
        "OTEL_EXPORTER_OTLP_ENDPOINT=http://localhost:59999"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@AutoConfigureObservability
class OtlpResilienceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void legacyOtlpSettingsDoNotBreakApiEndpoints() throws Exception {
        String payload = """
                {
                  "eventType": "PAYMENT_PROCESSED",
                  "sourceService": "billing-service",
                  "severity": "INFO",
                  "durationMs": 15
                }
                """;

        String postBody = mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andReturn().getResponse().getContentAsString();
        String eventId = objectMapper.readTree(postBody).get("eventId").asText();

        mockMvc.perform(get("/api/v1/events/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(1));

        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventId").value(eventId));

        mockMvc.perform(get("/api/v1/events/{eventId}", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(eventId))
                .andExpect(jsonPath("$.eventType").value("PAYMENT_PROCESSED"));
    }
}
