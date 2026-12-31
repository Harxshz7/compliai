package com.example.api.notification;

/**
 * Channel-neutral payload. Each channel decides how to render it: email uses
 * a Thymeleaf template, WhatsApp sends a text message.
 */
public record NotificationMessage(
        NotificationEventType eventType,
        String recipientEmail,
        String recipientName,
        String recipientPhone,
        String subject,
        String body,
        String linkUrl,
        String unsubscribeUrl) {
}
