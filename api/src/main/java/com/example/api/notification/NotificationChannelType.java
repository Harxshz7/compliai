package com.example.api.notification;

/** Delivery channels supported by the notification service. */
public enum NotificationChannelType {
    EMAIL,
    WHATSAPP,
    IN_APP;

    public static NotificationChannelType parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Channel is required");
        }
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown channel: " + value);
        }
    }
}
