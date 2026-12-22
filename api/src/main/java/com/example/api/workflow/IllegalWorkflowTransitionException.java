package com.example.api.workflow;

/** The requested state change is not an edge configured in the workflow. */
public class IllegalWorkflowTransitionException extends RuntimeException {

    public IllegalWorkflowTransitionException(String message) {
        super(message);
    }
}
