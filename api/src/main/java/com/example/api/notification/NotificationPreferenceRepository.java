package com.example.api.notification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface NotificationPreferenceRepository extends TenantScopedRepository<NotificationPreference> {

    List<NotificationPreference> findByTenantIdAndUserId(UUID tenantId, UUID userId);

    Optional<NotificationPreference> findByTenantIdAndUserIdAndEventTypeAndChannel(
            UUID tenantId, UUID userId, String eventType, String channel);
}
