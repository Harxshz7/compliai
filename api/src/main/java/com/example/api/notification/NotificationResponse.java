package com.example.api.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A notification for the current user, with and its channel deliveries. */
public record NotificationResponse(
        UUID id,
        String eventType,
        String subject,
        String body,
        String linkPath,
        boolean read,
        Instant readAt,
        Instant createdAt,
        List<NotificationDeliveryResponse> deliveries) {
}
