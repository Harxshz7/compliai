package com.example.api.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.api.tenant.TenantScopedRepository;

public interface NotificationDeliveryRepository extends TenantScopedRepository<NotificationDelivery> {

    List<NotificationDelivery> findByTenantIdAndNotificationIdOrderByChannelAsc(
            UUID tenantId, UUID notificationId);

    List<NotificationDelivery> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    /** Deliveries ready for a send attempt. Runs without a tenant context. */
    @Query("""
            select d from NotificationDelivery d
            where d.status in ('PENDING', 'RETRYING')
              and (d.nextAttemptAt is null or d.nextAttemptAt <= :now)
            order by d.createdAt asc
            """)
    List<NotificationDelivery> findDue(@Param("now") Instant now);
}
