package com.example.api.reminder;

import java.time.LocalDate;
import java.util.UUID;

/** One reminder row shown in the calendar or a list. */
public record ReminderResponse(
        UUID id,
        String sourceType,
        UUID sourceId,
        UUID businessId,
        String title,
        LocalDate dueDate,
        LocalDate remindOn,
        Integer daysBefore,
        String status) {
}
