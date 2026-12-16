package com.example.telemetry.exception;

/**
 * Thrown when the bounded asynchronous event ingestion queue is full and cannot accept new tasks.
 */
public class IngestionQueueFullException extends RuntimeException {

    public IngestionQueueFullException(String message, Throwable cause) {
        super(message, cause);
    }
}
