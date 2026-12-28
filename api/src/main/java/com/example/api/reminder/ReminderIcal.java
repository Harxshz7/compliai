package com.example.api.reminder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Builds an RFC 5545 calendar with one all-day event per due date. */
public final class ReminderIcal {

    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final int MAX_LINE = 74;

    private ReminderIcal() {
    }

    public static String format(List<CalendarEventResponse> events, Instant generatedAt) {
        StringBuilder ical = new StringBuilder();
        append(ical, "BEGIN:VCALENDAR");
        append(ical, "VERSION:2.0");
        append(ical, "PRODID:-//Compliance Calendar//EN");
        append(ical, "CALSCALE:GREGORIAN");
        append(ical, "METHOD:PUBLISH");
        append(ical, "X-WR-CALNAME:Compliance calendar");
        append(ical, "X-WR-TIMEZONE:Asia/Kolkata");

        for (CalendarEventResponse event : events) {
            append(ical, "BEGIN:VEVENT");
            append(ical, "UID:" + event.kind() + "-" + event.sourceId() + "-" + event.date() + "@compliance.api");
            append(ical, "DTSTAMP:" + STAMP.format(generatedAt));
            append(ical, "DTSTART;VALUE=DATE:" + DATE.format(event.date()));
            append(ical, "DTEND;VALUE=DATE:" + DATE.format(nextDay(event.date())));
            append(ical, "SUMMARY:" + escape(summary(event)));
            append(ical, "DESCRIPTION:" + escape(description(event)));
            append(ical, "CATEGORIES:" + escape(kindLabel(event.kind())));
            append(ical, "STATUS:CONFIRMED");
            append(ical, "TRANSP:TRANSPARENT");
            append(ical, "END:VEVENT");
        }

        append(ical, "END:VCALENDAR");
        return ical.toString();
    }

    private static String summary(CalendarEventResponse event) {
        String title = event.title() == null ? "Compliance item" : event.title();
        return statusLabel(event.status()) + ": " + title;
    }

    private static String description(CalendarEventResponse event) {
        StringBuilder text = new StringBuilder();
        text.append(kindLabel(event.kind()));
        if (event.businessName() != null) {
            text.append(" for ").append(event.businessName());
        }
        text.append(". Status: ").append(statusLabel(event.status())).append('.');
        return text.toString();
    }

    static String kindLabel(String kind) {
        return ReminderSourceType.DOCUMENT_EXPIRY.equals(kind) ? "Document renewal" : "Rule due date";
    }

    static String statusLabel(String status) {
        return switch (status) {
            case "OVERDUE" -> "Overdue";
            case "DUE_TODAY" -> "Due today";
            case "DUE_SOON" -> "Due soon";
            case "COMPLETED" -> "Completed";
            default -> "Upcoming";
        };
    }

    private static LocalDate nextDay(LocalDate date) {
        return date.plusDays(1);
    }

    /** Folds a long line at 74 characters, as RFC 5545 asks. */
    private static void append(StringBuilder out, String line) {
        int index = 0;
        while (index < line.length()) {
            int end = Math.min(index + MAX_LINE, line.length());
            if (index > 0) {
                out.append(' ');
            }
            out.append(line, index, end).append("\r\n");
            index = end;
        }
        if (line.isEmpty()) {
            out.append("\r\n");
        }
    }

    /** Escapes a text value for an iCal property. */
    static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n");
    }
}
