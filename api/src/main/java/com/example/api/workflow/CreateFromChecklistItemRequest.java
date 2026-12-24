package com.example.api.workflow;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /applications/from-checklist-item. Title is optional. */
public record CreateFromChecklistItemRequest(
        @NotNull(message = "Choose a checklist item")
        UUID checklistItemId,

        @Size(max = 200, message = "Application title must be 200 characters or fewer")
        String title) {
}
