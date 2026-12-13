package com.example.telemetry.controller;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.EventIngestionRequest;
import com.example.telemetry.model.EventIngestionResponse;
import com.example.telemetry.model.EventSummaryResponse;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.service.EventIngestionService;
import com.example.telemetry.service.TelemetryMetricsRecorder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller exposing event ingestion and summary aggregation endpoints.
 */
@Slf4j
@RestController
@RequestMapping(value = "/api/v1/events", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class EventController {

    private static final String ENDPOINT_INGEST = "/api/v1/events";
    private static final String ENDPOINT_SUMMARY = "/api/v1/events/summary";
    private static final String ENDPOINT_EVENT_BY_ID = "/api/v1/events/{eventId}";

    private final EventIngestionService eventIngestionService;
    private final TelemetryMetricsRecorder metricsRecorder;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EventIngestionResponse> ingestEvent(@Valid @RequestBody EventIngestionRequest request) {
        long startNanos = System.nanoTime();
        log.info("Received POST {} request for eventType={} sourceService={}",
                ENDPOINT_INGEST, request.getEventType(), request.getSourceService());

        EventIngestionResponse response = eventIngestionService.ingest(request);
        metricsRecorder.recordEndpointOutcome(
                ENDPOINT_INGEST, "success", "NONE", System.nanoTime() - startNanos);

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/summary")
    public ResponseEntity<EventSummaryResponse> getSummary() {
        long startNanos = System.nanoTime();
        log.info("Received GET {} request", ENDPOINT_SUMMARY);

        EventSummaryResponse summary = eventIngestionService.getSummary();
        metricsRecorder.recordEndpointOutcome(
                ENDPOINT_SUMMARY, "success", "NONE", System.nanoTime() - startNanos);

        return ResponseEntity.ok(summary);
    }

    @GetMapping
    public ResponseEntity<?> getEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String since,
            @RequestParam(required = false) String metadata,
            @RequestParam(required = false) String view,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "0") int featurePage) {
        long startNanos = System.nanoTime();
        log.info("Received GET {} request eventType={} period={} since={} metadata={} view={} page={} featurePage={}",
                ENDPOINT_INGEST, eventType, period, since, metadata, view, page, featurePage);

        if (view != null) {
            if (!"dashboard".equals(view)) {
                throw new IllegalArgumentException("Invalid view '" + view + "'. Allowed value: dashboard");
            }
            DashboardResponse dashboard = eventIngestionService.getDashboard(period, since, page, featurePage);
            metricsRecorder.recordEndpointOutcome(
                    ENDPOINT_INGEST, "success", "NONE", System.nanoTime() - startNanos);
            return ResponseEntity.ok(dashboard);
        }

        List<TelemetryEvent> events = eventIngestionService.getEvents(eventType, period, since, metadata);
        metricsRecorder.recordEndpointOutcome(
                ENDPOINT_INGEST, "success", "NONE", System.nanoTime() - startNanos);

        return ResponseEntity.ok(events);
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<TelemetryEvent> getEventById(@PathVariable String eventId) {
        long startNanos = System.nanoTime();
        log.info("Received GET {} request eventId={}", ENDPOINT_EVENT_BY_ID, eventId);

        TelemetryEvent event = eventIngestionService.getEventById(eventId);
        metricsRecorder.recordEndpointOutcome(
                ENDPOINT_EVENT_BY_ID, "success", "NONE", System.nanoTime() - startNanos);

        return ResponseEntity.ok(event);
    }
}
