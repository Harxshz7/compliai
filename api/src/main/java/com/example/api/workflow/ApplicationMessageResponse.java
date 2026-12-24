package com.example.api.workflow;

import java.time.Instant;
import java.util.UUID;

/** Public view of a comment or query response on an application. */
public record ApplicationMessageResponse(
        UUID id,
        String kind,
        String body,
        UUID authorUserId,
        String authorName,
        Instant createdAt) {
}
