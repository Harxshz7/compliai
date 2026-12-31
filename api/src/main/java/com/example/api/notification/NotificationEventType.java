package com.example.api.notification;

/** Domain events that can produce notifications. */
public enum NotificationEventType {
    REMINDER,
    STATUS_CHANGE,
    QUERY_RAISED;

    public static NotificationEventType parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Event type is required");
        }
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown event type: " + value);
        }
    }
}
