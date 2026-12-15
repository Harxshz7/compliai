package com.example.api.checklist;

import java.util.Map;

/** Rejects a checklist item update with field-level messages. */
public class ChecklistValidationException extends RuntimeException {

    private final Map<String, String> fields;

    public ChecklistValidationException(Map<String, String> fields) {
        super("Please check the highlighted fields.");
        this.fields = Map.copyOf(fields);
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
