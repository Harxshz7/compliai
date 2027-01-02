package com.example.api.reminder;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Published after the planner runs, listing the tenant's reminders for today. */
public record RemindersDueEvent(
        UUID tenantId,
        LocalDate date,
        List<DueReminder> reminders) {

    public record DueReminder(
            UUID reminderId,
            String title,
            LocalDate dueDate,
            int daysBefore,
            String sourceType,
            UUID businessId) {
    }
}
