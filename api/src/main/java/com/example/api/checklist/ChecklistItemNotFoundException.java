package com.example.api.checklist;

import java.util.UUID;

/** The checklist item does not exist, or belongs to another tenant. */
public class ChecklistItemNotFoundException extends RuntimeException {

    public ChecklistItemNotFoundException(UUID id) {
        super("No checklist item with id " + id + " in this workspace.");
    }
}
