package com.example.api.notification;

import java.util.List;
import java.util.UUID;

/** Input for creating one notification per recipient user. */
public record NotificationRequest(
        UUID tenantId,
        NotificationEventType eventType,
        List<UUID> recipientUserIds,
        String subject,
        String body,
        String linkPath,
        String dedupeKey) {
}
