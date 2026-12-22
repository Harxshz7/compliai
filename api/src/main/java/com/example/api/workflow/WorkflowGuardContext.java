package com.example.api.workflow;

import java.util.Set;
import java.util.UUID;

/** The facts a guard needs to decide whether a transition may fire. */
public record WorkflowGuardContext(
        UUID tenantId,
        Application application,
        UUID actorUserId,
        Set<String> actorRoles) {

    public WorkflowGuardContext {
        actorRoles = actorRoles == null ? Set.of() : Set.copyOf(actorRoles);
    }
}
