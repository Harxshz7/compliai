package com.example.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings for the Redis-backed extraction queue and its worker. */
@ConfigurationProperties(prefix = "app.extraction")
public record ExtractionProperties(
        String queueKey,
        boolean workerEnabled,
        long workerDelayMs,
        int batchSize) {

    public ExtractionProperties {
        if (queueKey == null || queueKey.isBlank()) {
            queueKey = "documents:extraction:queue";
        }
        if (workerDelayMs <= 0) {
            workerDelayMs = 2000;
        }
        if (batchSize <= 0) {
            batchSize = 10;
        }
    }

    public static ExtractionProperties defaults() {
        return new ExtractionProperties("documents:extraction:queue", false, 2000, 10);
    }
}
