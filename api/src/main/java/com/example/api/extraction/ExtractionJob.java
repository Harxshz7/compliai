package com.example.api.extraction;

import java.util.UUID;

/** One queued extraction request. Carries the tenant so the worker can scope queries. */
public record ExtractionJob(UUID documentId, UUID tenantId) {
}
