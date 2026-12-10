package com.example.telemetry.exception;

/**
 * Exception thrown when a requested telemetry event cannot be found by its eventId.
 */
public class EventNotFoundException extends RuntimeException {

    public EventNotFoundException(String eventId) {
        super("Telemetry event not found for eventId=" + eventId);
    }
}
