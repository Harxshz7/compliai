package com.example.api.notification;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.api.security.AuthenticatedUser;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;

/**
 * Creates notification records and their per-channel deliveries, and serves
 * the in-app inbox and delivery status views.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationPreferenceService preferenceService;
    private final NotificationChannelRegistry channelRegistry;
    private final AppUserRepository appUserRepository;
    private final int maxAttempts;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            NotificationPreferenceService preferenceService,
            NotificationChannelRegistry channelRegistry,
            AppUserRepository appUserRepository,
            @Value("${app.notifications.max-attempts:5}") int maxAttempts,
            Clock clock) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.preferenceService = preferenceService;
        this.channelRegistry = channelRegistry;
        this.appUserRepository = appUserRepository;
        this.maxAttempts = maxAttempts;
        this.clock = clock;
    }

    /**
     * Fans an event out to its recipients. A user gets one notification row and
     * one delivery per enabled channel. A non-null dedupe key makes the fan-out
     * idempotent (for example a reminder sent twice on the same day).
     */
    @Transactional
    public int publish(NotificationRequest request) {
        Instant now = clock.instant();
        int created = 0;
        for (UUID userId : request.recipientUserIds()) {
            AppUser user = appUserRepository.findByIdAndTenantId(userId, request.tenantId())
                    .orElse(null);
            if (user == null || !"ACTIVE".equals(user.getStatus())) {
                continue;
            }
            if (request.dedupeKey() != null && notificationRepository
                    .existsByTenantIdAndUserIdAndDedupeKey(
                            request.tenantId(), userId, request.dedupeKey())) {
                continue;
            }

            List<NotificationChannelType> channels = new ArrayList<>();
            for (NotificationChannelType channel : NotificationChannelType.values()) {
                if (!channelRegistry.isEnabled(channel)) {
                    continue;
                }
                if (request.eventType() == NotificationEventType.REMINDER
                        && channel == NotificationChannelType.WHATSAPP) {
                    // Reminders are planned in bulk; keep WhatsApp opt-in only.
                }
                if (preferenceService.isEnabled(
                        request.tenantId(), userId, request.eventType(), channel)) {
                    channels.add(channel);
                }
            }
            if (channels.isEmpty()) {
                continue;
            }

            Notification notification = new Notification();
            notification.setTenantId(request.tenantId());
            notification.setUserId(userId);
            notification.setEventType(request.eventType().name());
            notification.setSubject(request.subject());
            notification.setBody(request.body());
            notification.setLinkPath(request.linkPath());
            notification.setDedupeKey(request.dedupeKey());
            Notification saved = notificationRepository.save(notification);

            for (NotificationChannelType channel : channels) {
                NotificationDelivery delivery = new NotificationDelivery();
                delivery.setTenantId(request.tenantId());
                delivery.setNotificationId(saved.getId());
                delivery.setUserId(userId);
                delivery.setChannel(channel.name());
                delivery.setMaxAttempts(maxAttempts);
                if (channel == NotificationChannelType.IN_APP) {
                    delivery.setStatus(DeliveryStatus.SENT.name());
                    delivery.setSentAt(now);
                } else {
                    delivery.setStatus(DeliveryStatus.PENDING.name());
                    delivery.setNextAttemptAt(now);
                }
                deliveryRepository.save(delivery);
            }
            created++;
        }
        return created;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listForUser(AuthenticatedUser actor) {
        List<NotificationResponse> result = new ArrayList<>();
        for (Notification notification : notificationRepository
                .findByTenantIdAndUserIdOrderByCreatedAtDesc(actor.tenantId(), actor.userId())) {
            List<NotificationDeliveryResponse> deliveries = deliveriesFor(notification);
            boolean inApp = deliveries.stream().anyMatch(delivery ->
                    NotificationChannelType.IN_APP.name().equals(delivery.channel())
                            && !DeliveryStatus.SKIPPED.name().equals(delivery.status()));
            if (!inApp) {
                continue;
            }
            result.add(toResponse(notification, deliveries));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public long unreadCount(AuthenticatedUser actor) {
        return listForUser(actor).stream().filter(notification -> !notification.read()).count();
    }

    @Transactional
    public void markRead(AuthenticatedUser actor, UUID notificationId) {
        Notification notification = notificationRepository
                .findByIdAndTenantIdAndUserId(notificationId, actor.tenantId(), actor.userId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Notification not found"));
        if (notification.getReadAt() == null) {
            notification.setReadAt(clock.instant());
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public void markAllRead(AuthenticatedUser actor) {
        Instant now = clock.instant();
        for (NotificationResponse view : listForUser(actor)) {
            if (view.read()) {
                continue;
            }
            notificationRepository
                    .findByIdAndTenantIdAndUserId(view.id(), actor.tenantId(), actor.userId())
                    .ifPresent(notification -> {
                        notification.setReadAt(now);
                        notificationRepository.save(notification);
                    });
        }
    }

    /** Admin view of every delivery in the tenant, newest first. */
    @Transactional(readOnly = true)
    public List<NotificationDeliveryResponse> listDeliveries(AuthenticatedUser actor) {
        return deliveryRepository.findByTenantIdOrderByCreatedAtDesc(actor.tenantId())
                .stream()
                .map(NotificationDeliveryResponse::from)
                .toList();
    }

    private List<NotificationDeliveryResponse> deliveriesFor(Notification notification) {
        return deliveryRepository
                .findByTenantIdAndNotificationIdOrderByChannelAsc(
                        notification.getTenantId(), notification.getId())
                .stream()
                .map(NotificationDeliveryResponse::from)
                .toList();
    }

    private static NotificationResponse toResponse(Notification notification,
            List<NotificationDeliveryResponse> deliveries) {
        return new NotificationResponse(
                notification.getId(),
                notification.getEventType(),
                notification.getSubject(),
                notification.getBody(),
                notification.getLinkPath(),
                notification.getReadAt() != null,
                notification.getReadAt(),
                notification.getCreatedAt(),
                deliveries);
    }
}
