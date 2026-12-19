package com.example.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Threshold used when deciding whether extracted fields can be auto-verified. */
@ConfigurationProperties(prefix = "app.verification")
public record VerificationProperties(double confidenceThreshold) {

    public VerificationProperties {
        if (confidenceThreshold <= 0 || confidenceThreshold > 1) {
            confidenceThreshold = 0.85;
        }
    }

    public static VerificationProperties defaults() {
        return new VerificationProperties(0.85);
    }
}
