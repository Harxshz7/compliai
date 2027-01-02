package com.example.api.notification;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Finds due deliveries and hands each one to {@link NotificationDeliveryProcessor}
 * in its own transaction, so one bad delivery cannot roll back the batch.
 */
@Service
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDeliveryProcessor processor;
    private final Clock clock;

    public NotificationDispatcher(NotificationDeliveryRepository deliveryRepository,
            NotificationDeliveryProcessor processor,
            Clock clock) {
        this.deliveryRepository = deliveryRepository;
        this.processor = processor;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.notifications.dispatch-interval-ms:2000}")
    public void dispatchDue() {
        Instant now = clock.instant();
        for (NotificationDelivery delivery : deliveryRepository.findDue(now)) {
            try {
                processor.process(delivery.getId(), delivery.getTenantId());
            } catch (Exception ex) {
                log.warn("Notification delivery {} failed unexpectedly: {}",
                        delivery.getId(), ex.getMessage());
            }
        }
    }
}
