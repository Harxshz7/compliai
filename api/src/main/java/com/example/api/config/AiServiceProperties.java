package com.example.api.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings for calls from the API to the AI extraction service. */
@ConfigurationProperties(prefix = "app.ai")
public record AiServiceProperties(String baseUrl, Duration timeout) {

    public AiServiceProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8000";
        }
        if (timeout == null) {
            timeout = Duration.ofSeconds(75);
        }
    }
}
