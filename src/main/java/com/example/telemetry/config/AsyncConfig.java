package com.example.telemetry.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Configures the bounded asynchronous executor used for background telemetry event ingestion,
 * propagating Micrometer tracing and MDC context to worker threads.
 */
@Configuration
public class AsyncConfig {

    public static final String EVENT_INGESTION_EXECUTOR = "eventIngestionExecutor";

    @Bean(name = EVENT_INGESTION_EXECUTOR)
    public TaskExecutor eventIngestionExecutor(
            @Value("${telemetry.ingestion.async.core-pool-size:4}") int corePoolSize,
            @Value("${telemetry.ingestion.async.max-pool-size:16}") int maxPoolSize,
            @Value("${telemetry.ingestion.async.queue-capacity:1000}") int queueCapacity,
            @Value("${telemetry.ingestion.async.await-termination-seconds:10}") int awaitTerminationSeconds) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("event-ingest-");
        executor.setTaskDecorator(new ContextPropagatingTaskDecorator());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(awaitTerminationSeconds);
        executor.initialize();
        return executor;
    }
}
