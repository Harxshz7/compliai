package com.example.api.notification;

import java.time.Instant;
import java.util.UUID;

/** Delivery status for one channel of a notification. */
public record NotificationDeliveryResponse(
        UUID id,
        String channel,
        String status,
        int attempts,
        int maxAttempts,
        Instant nextAttemptAt,
        Instant lastAttemptAt,
        Instant sentAt,
        String lastError,
        String providerMessageId) {

    public static NotificationDeliveryResponse from(NotificationDelivery delivery) {
        return new NotificationDeliveryResponse(
                delivery.getId(),
                delivery.getChannel(),
                delivery.getStatus(),
                delivery.getAttempts() == null ? 0 : delivery.getAttempts(),
                delivery.getMaxAttempts() == null ? 0 : delivery.getMaxAttempts(),
                delivery.getNextAttemptAt(),
                delivery.getLastAttemptAt(),
                delivery.getSentAt(),
                delivery.getLastError(),
                delivery.getProviderMessageId());
    }
}
