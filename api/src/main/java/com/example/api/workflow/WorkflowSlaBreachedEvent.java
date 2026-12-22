package com.example.api.workflow;

import java.time.Instant;
import java.util.UUID;

/** Domain event emitted when an application passes its state SLA deadline. */
public record WorkflowSlaBreachedEvent(
        UUID applicationId,
        UUID tenantId,
        String stateCode,
        Instant slaDueAt,
        Instant breachedAt) {
}
