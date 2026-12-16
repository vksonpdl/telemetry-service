package com.example.telemetry.exception;

import com.example.telemetry.model.ErrorResponse;
import com.example.telemetry.model.Severity;
import com.example.telemetry.service.TelemetryMetricsRecorder;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * Global exception handler returning standardized JSON error payloads and recording error metrics.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final String CODE_VALIDATION_ERROR = "VALIDATION_ERROR";
    private static final String CODE_INVALID_SEVERITY = "INVALID_SEVERITY";
    private static final String CODE_MALFORMED_JSON = "MALFORMED_JSON";
    private static final String CODE_EVENT_NOT_FOUND = "EVENT_NOT_FOUND";
    private static final String CODE_QUEUE_FULL = "QUEUE_FULL";
    private static final String CODE_STORAGE_UNAVAILABLE = "STORAGE_UNAVAILABLE";
    private static final String CODE_INTERNAL_ERROR = "INTERNAL_ERROR";
    private static final String ENDPOINT_EVENT_BY_ID = "/api/v1/events/{eventId}";

    private final TelemetryMetricsRecorder metricsRecorder;

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        if (message.isBlank()) {
            message = "Request validation failed";
        }
        return buildErrorResponse(HttpStatus.BAD_REQUEST, CODE_VALIDATION_ERROR, message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableMessage(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        Throwable cause = ex.getCause();
        if (cause instanceof InvalidFormatException invalidFormat
                && Severity.class.equals(invalidFormat.getTargetType())) {
            return buildErrorResponse(
                    HttpStatus.BAD_REQUEST,
                    CODE_INVALID_SEVERITY,
                    "Invalid severity value. Allowed values: INFO, WARN, ERROR",
                    request);
        }
        return buildErrorResponse(
                HttpStatus.BAD_REQUEST,
                CODE_MALFORMED_JSON,
                "Malformed JSON request payload",
                request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(
            IllegalArgumentException ex, HttpServletRequest request) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, CODE_VALIDATION_ERROR, ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatchException(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String message = "Invalid value for parameter '" + ex.getName() + "'";
        return buildErrorResponse(HttpStatus.BAD_REQUEST, CODE_VALIDATION_ERROR, message, request);
    }

    @ExceptionHandler(EventNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleEventNotFoundException(
            EventNotFoundException ex, HttpServletRequest request) {
        return buildErrorResponse(
                HttpStatus.NOT_FOUND,
                CODE_EVENT_NOT_FOUND,
                ex.getMessage(),
                ENDPOINT_EVENT_BY_ID);
    }

    @ExceptionHandler(IngestionQueueFullException.class)
    public ResponseEntity<ErrorResponse> handleIngestionQueueFullException(
            IngestionQueueFullException ex, HttpServletRequest request) {
        log.warn("Ingestion queue saturated for request {}: {}",
                request != null ? request.getRequestURI() : "unknown", ex.getMessage());
        return buildErrorResponse(
                HttpStatus.SERVICE_UNAVAILABLE,
                CODE_QUEUE_FULL,
                ex.getMessage(),
                request);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleDataAccessException(
            DataAccessException ex, HttpServletRequest request) {
        log.error("Database failure processing request {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return buildErrorResponse(
                HttpStatus.SERVICE_UNAVAILABLE,
                CODE_STORAGE_UNAVAILABLE,
                "Telemetry storage is temporarily unavailable",
                request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(
            Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception processing request {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return buildErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                CODE_INTERNAL_ERROR,
                "An unexpected internal error occurred",
                request);
    }

    private ResponseEntity<ErrorResponse> buildErrorResponse(
            HttpStatus status, String errorCode, String errorMessage, HttpServletRequest request) {
        String endpoint = request != null ? request.getRequestURI() : "unknown";
        return buildErrorResponse(status, errorCode, errorMessage, endpoint);
    }

    private ResponseEntity<ErrorResponse> buildErrorResponse(
            HttpStatus status, String errorCode, String errorMessage, String endpoint) {
        metricsRecorder.recordError(errorCode);
        metricsRecorder.recordEndpointOutcome(endpoint, "error", errorCode, 0L);

        log.warn("Request failed endpoint={} status={} errorCode={} errorMessage={}",
                endpoint, status.value(), errorCode, errorMessage);

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.builder()
                        .errorCode(errorCode)
                        .errorMessage(errorMessage)
                        .build());
    }
}
