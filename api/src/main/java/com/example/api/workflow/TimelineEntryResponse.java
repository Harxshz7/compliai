package com.example.api.workflow;

import java.time.Instant;
import java.util.UUID;

/**
 * One entry of the application tracker timeline. {@code type} is one of
 * STATE_CHANGE, COMMENT or QUERY_RESPONSE.
 */
public record TimelineEntryResponse(
        UUID id,
        String type,
        Instant at,
        UUID actorUserId,
        String actorName,
        String fromState,
        String toState,
        String transition,
        String eventType,
        String body) {
}
