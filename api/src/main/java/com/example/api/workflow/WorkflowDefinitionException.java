package com.example.api.workflow;

/** The workflow configuration is missing or invalid. */
public class WorkflowDefinitionException extends RuntimeException {

    public WorkflowDefinitionException(String message) {
        super(message);
    }
}
