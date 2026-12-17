package com.example.api.document;

import java.util.Map;

/** A document request failed validation. Carries per-field messages. */
public class DocumentValidationException extends RuntimeException {

    private final Map<String, String> fields;

    public DocumentValidationException(Map<String, String> fields) {
        super("Please check the document details.");
        this.fields = fields;
    }

    public DocumentValidationException(String field, String message) {
        this(Map.of(field, message));
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
