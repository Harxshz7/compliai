package com.example.api.checklist;

import java.time.LocalDate;

/** Patch body for a checklist item: change status, due date or both. */
public record ChecklistItemUpdateRequest(String status, LocalDate dueDate) {
}
