package com.example.api.document;

import java.util.UUID;

/** The document does not exist in this tenant, or it was deleted. */
public class DocumentNotFoundException extends RuntimeException {

    public DocumentNotFoundException(UUID id) {
        super("No document with id " + id + " in this workspace.");
    }
}
