package com.example.api.checklist;

import java.util.UUID;

/** The business has no checklist yet, or belongs to another tenant. */
public class ChecklistNotFoundException extends RuntimeException {

    public ChecklistNotFoundException(UUID businessId) {
        super("No checklist for business " + businessId + " in this workspace.");
    }
}
