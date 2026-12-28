package com.example.api.reminder;

import java.time.LocalDate;
import java.util.UUID;

/** Outcome of one scheduler run for a tenant. */
public record ReminderRunResponse(
        UUID tenantId,
        LocalDate asOf,
        int sources,
        int created,
        int removed) {
}
