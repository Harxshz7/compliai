package com.example.api.workflow;

import java.util.List;

/** The actor's roles are not allowed to take this transition. */
public class WorkflowRoleException extends RuntimeException {

    private final List<String> allowedRoles;
    private final List<String> actorRoles;

    public WorkflowRoleException(String fromState, String toState,
            List<String> allowedRoles, List<String> actorRoles) {
        super("Role is not allowed to transition from " + fromState + " to " + toState);
        this.allowedRoles = List.copyOf(allowedRoles);
        this.actorRoles = List.copyOf(actorRoles);
    }

    public List<String> getAllowedRoles() {
        return allowedRoles;
    }

    public List<String> getActorRoles() {
        return actorRoles;
    }
}
