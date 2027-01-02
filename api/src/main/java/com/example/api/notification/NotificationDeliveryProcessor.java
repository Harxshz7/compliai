package com.example.api.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;

/**
 * Sends one due delivery in its own transaction. A failed send is retried with
 * exponential backoff ({@code base-delay * 2^(attempts-1)}, capped at
 * {@code max-delay}) until {@code max-attempts} is reached, then FAILED.
 */
@Service
public class NotificationDeliveryProcessor {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryProcessor.class);

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final AppUserRepository appUserRepository;
    private final NotificationChannelRegistry channelRegistry;
    private final UnsubscribeService unsubscribeService;
    private final String publicBaseUrl;
    private final Duration baseDelay;
    private final Duration maxDelay;
    private final Clock clock;

    public NotificationDeliveryProcessor(NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            AppUserRepository appUserRepository,
            NotificationChannelRegistry channelRegistry,
            UnsubscribeService unsubscribeService,
            @Value("${app.notifications.public-base-url:http://localhost:8080}") String publicBaseUrl,
            @Value("${app.notifications.retry.base-delay:PT30S}") Duration baseDelay,
            @Value("${app.notifications.retry.max-delay:PT1H}") Duration maxDelay,
            Clock clock) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.appUserRepository = appUserRepository;
        this.channelRegistry = channelRegistry;
        this.unsubscribeService = unsubscribeService;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        this.baseDelay = baseDelay;
        this.maxDelay = maxDelay;
        this.clock = clock;
    }

    @Transactional
    public void process(UUID deliveryId, UUID tenantId) {
        NotificationDelivery delivery = deliveryRepository
                .findByIdAndTenantId(deliveryId, tenantId)
                .orElse(null);
        if (delivery == null) {
            return;
        }
        if (!DeliveryStatus.PENDING.name().equals(delivery.getStatus())
                && !DeliveryStatus.RETRYING.name().equals(delivery.getStatus())) {
            return;
        }
        attempt(delivery, clock.instant());
    }

    private void attempt(NotificationDelivery delivery, Instant now) {
        Notification notification = notificationRepository
                .findByIdAndTenantId(delivery.getNotificationId(), delivery.getTenantId())
                .orElse(null);
        if (notification == null) {
            delivery.setStatus(DeliveryStatus.FAILED.name());
            delivery.setLastError("Notification not found");
            delivery.setNextAttemptAt(null);
            deliveryRepository.save(delivery);
            return;
        }

        NotificationChannelType channelType;
        NotificationEventType eventType;
        try {
            channelType = NotificationChannelType.parse(delivery.getChannel());
            eventType = NotificationEventType.parse(notification.getEventType());
        } catch (IllegalArgumentException ex) {
            delivery.setStatus(DeliveryStatus.FAILED.name());
            delivery.setLastError(ex.getMessage());
            delivery.setNextAttemptAt(null);
            deliveryRepository.save(delivery);
            return;
        }

        Optional<NotificationChannel> channel = channelRegistry.active(channelType);
        if (channel.isEmpty()) {
            delivery.setStatus(DeliveryStatus.SKIPPED.name());
            delivery.setLastError("Channel disabled");
            delivery.setNextAttemptAt(null);
            deliveryRepository.save(delivery);
            return;
        }

        AppUser user = appUserRepository
                .findByIdAndTenantId(delivery.getUserId(), delivery.getTenantId())
                .orElse(null);
        if (user == null) {
            recordFailure(delivery, now, "Recipient not found");
            return;
        }

        delivery.setAttempts((delivery.getAttempts() == null ? 0 : delivery.getAttempts()) + 1);
        delivery.setLastAttemptAt(now);

        String linkUrl = notification.getLinkPath() == null
                ? null
                : publicBaseUrl + notification.getLinkPath();
        String unsubscribeUrl = channelType == NotificationChannelType.EMAIL
                ? unsubscribeService.unsubscribeUrl(delivery.getTenantId(), delivery.getUserId(), eventType)
                : null;

        NotificationMessage message = new NotificationMessage(
                eventType,
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                notification.getSubject(),
                notification.getBody(),
                linkUrl,
                unsubscribeUrl);

        ChannelResult result;
        try {
            result = channel.get().send(message);
        } catch (Exception ex) {
            log.warn("Notification delivery {} failed: {}", delivery.getId(), ex.getMessage());
            result = ChannelResult.failed(ex.getMessage());
        }
        if (result.success()) {
            delivery.setStatus(DeliveryStatus.SENT.name());
            delivery.setSentAt(now);
            delivery.setNextAttemptAt(null);
            delivery.setLastError(null);
            delivery.setProviderMessageId(result.providerMessageId());
            deliveryRepository.save(delivery);
        } else {
            recordFailure(delivery, now, result.error());
        }
    }

    private void recordFailure(NotificationDelivery delivery, Instant now, String error) {
        int attempts = delivery.getAttempts() == null ? 0 : delivery.getAttempts();
        int max = delivery.getMaxAttempts() == null ? 5 : delivery.getMaxAttempts();
        String message = error == null || error.isBlank() ? "Delivery failed" : error;
        if (message.length() > 1000) {
            message = message.substring(0, 1000);
        }
        delivery.setLastError(message);
        if (attempts >= max) {
            delivery.setStatus(DeliveryStatus.FAILED.name());
            delivery.setNextAttemptAt(null);
        } else {
            delivery.setStatus(DeliveryStatus.RETRYING.name());
            delivery.setNextAttemptAt(now.plus(backoff(attempts)));
        }
        deliveryRepository.save(delivery);
    }

    Duration backoff(int attempts) {
        int exponent = Math.max(0, attempts - 1);
        long baseMillis = baseDelay.toMillis();
        long maxMillis = maxDelay.toMillis();
        long delay = baseMillis;
        for (int i = 0; i < exponent; i++) {
            if (delay >= maxMillis / 2) {
                delay = maxMillis;
                break;
            }
            delay = delay * 2;
        }
        return Duration.ofMillis(Math.min(delay, maxMillis));
    }
}
