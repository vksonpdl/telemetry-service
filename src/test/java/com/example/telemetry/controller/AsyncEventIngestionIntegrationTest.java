package com.example.telemetry.controller;

import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.store.EventStore;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@AutoConfigureObservability
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
        "telemetry.ingestion.async.core-pool-size=1",
        "telemetry.ingestion.async.max-pool-size=1",
        "telemetry.ingestion.async.queue-capacity=1"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AsyncEventIngestionIntegrationTest {

    private static final String VALID_PAYLOAD = """
            {
              "eventType": "ASYNC_INTEGRATION_TEST",
              "sourceService": "gateway",
              "severity": "INFO"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EventStore eventStore;

    @Test
    void postReturns202ImmediatelyWhenStoreIsDelayedAndReturns503WhenQueueIsFull() throws Exception {
        CountDownLatch storeEntered = new CountDownLatch(1);
        CountDownLatch releaseStore = new CountDownLatch(1);

        doAnswer(invocation -> {
            storeEntered.countDown();
            releaseStore.await(5, TimeUnit.SECONDS);
            return null;
        }).when(eventStore).record(any(TelemetryEvent.class));

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PAYLOAD))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        // 202 Accepted returned while EventStore.record(...) is still blocked on releaseStore
        assertThat(storeEntered.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(releaseStore.getCount()).isEqualTo(1L);

        // Occupies the single queue slot
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PAYLOAD))
                .andExpect(status().isAccepted());

        // Exceeds core=1, max=1, queue=1 -> 503 QUEUE_FULL
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PAYLOAD))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("QUEUE_FULL"))
                .andExpect(jsonPath("$.errorMessage").value("Event ingestion queue is full; please retry later"));

        releaseStore.countDown();

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("errorCode=\"QUEUE_FULL\"")));
    }

    @Test
    void backgroundStoreFailureIsIsolatedAndRecordsAsyncErrorMetricWithTraceCorrelation(CapturedOutput output)
            throws Exception {
        CountDownLatch failedLatch = new CountDownLatch(1);
        doAnswer(invocation -> {
            failedLatch.countDown();
            throw new RuntimeException("Simulated EventStore outage");
        }).when(eventStore).record(any(TelemetryEvent.class));

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PAYLOAD))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        assertThat(failedLatch.await(3, TimeUnit.SECONDS)).isTrue();

        Instant deadline = Instant.now().plus(Duration.ofSeconds(3));
        String prometheusBody = "";
        while (Instant.now().isBefore(deadline)) {
            prometheusBody = mockMvc.perform(get("/actuator/prometheus"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            if (prometheusBody.contains("errorCode=\"ASYNC_INGESTION_ERROR\"")) {
                break;
            }
            Thread.sleep(20);
        }

        assertThat(prometheusBody).contains("errorCode=\"ASYNC_INGESTION_ERROR\"");
        assertThat(output.getOut())
                .contains("Background ingestion failed")
                .contains("traceId")
                .contains("spanId");
    }
}
