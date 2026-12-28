package com.example.api.reminder;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A due date or renewal shown on the calendar. {@code status} is one of
 * OVERDUE, DUE_TODAY, DUE_SOON, UPCOMING or COMPLETED.
 */
public record CalendarEventResponse(
        String id,
        String kind,
        UUID sourceId,
        UUID businessId,
        String businessName,
        String title,
        LocalDate date,
        String status,
        long daysUntil) {
}
