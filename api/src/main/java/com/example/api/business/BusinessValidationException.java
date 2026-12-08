package com.example.api.business;

import java.util.Map;

/**
 * Rejects a business request with field-level messages the wizard can attach to
 * its inputs.
 */
public class BusinessValidationException extends RuntimeException {

    private final Map<String, String> fields;

    public BusinessValidationException(Map<String, String> fields) {
        super("Please check the highlighted fields.");
        this.fields = Map.copyOf(fields);
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
