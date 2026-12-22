package com.example.api.workflow;

import java.util.LinkedHashMap;
import java.util.Map;

/** Request validation failure in the workflow API. */
public class WorkflowValidationException extends RuntimeException {

    private final Map<String, String> fields;

    public WorkflowValidationException(String field, String message) {
        super(message);
        this.fields = new LinkedHashMap<>();
        this.fields.put(field, message);
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
