package com.example.api.workflow;

import java.util.List;

/** One or more guards for the transition did not pass. */
public class WorkflowGuardException extends RuntimeException {

    private final List<String> reasons;

    public WorkflowGuardException(String fromState, String toState, List<String> reasons) {
        super("Guards failed for transition from " + fromState + " to " + toState
                + ": " + String.join("; ", reasons));
        this.reasons = List.copyOf(reasons);
    }

    public List<String> getReasons() {
        return reasons;
    }
}
