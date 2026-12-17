package com.example.api.config;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** S3-compatible storage settings (MinIO in local and compose setups). */
@ConfigurationProperties(prefix = "app.s3")
public record S3StorageProperties(
        String endpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey,
        Duration presignTtl) {

    public S3StorageProperties {
        if (endpoint == null || endpoint.isBlank()) {
            endpoint = "http://localhost:9000";
        }
        if (region == null || region.isBlank()) {
            region = "us-east-1";
        }
        if (bucket == null || bucket.isBlank()) {
            bucket = "uploads";
        }
        if (presignTtl == null) {
            presignTtl = Duration.ofMinutes(5);
        }
        URI.create(endpoint); // fail fast on a malformed endpoint
    }
}
