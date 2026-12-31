package com.example.api.notification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface NotificationRepository extends TenantScopedRepository<Notification> {

    List<Notification> findByTenantIdAndUserIdOrderByCreatedAtDesc(UUID tenantId, UUID userId);

    boolean existsByTenantIdAndUserIdAndDedupeKey(UUID tenantId, UUID userId, String dedupeKey);

    Optional<Notification> findByIdAndTenantIdAndUserId(UUID id, UUID tenantId, UUID userId);
}
