package com.example.api.workflow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain event emitted by the workflow engine after a transition commits. */
public record WorkflowTransitionEvent(
        String eventType,
        String transitionCode,
        String workflowCode,
        UUID applicationId,
        UUID tenantId,
        String fromState,
        String toState,
        UUID actorUserId,
        List<String> actorRoles,
        String comment,
        Instant occurredAt) {

    public WorkflowTransitionEvent {
        actorRoles = actorRoles == null ? List.of() : List.copyOf(actorRoles);
    }
}
