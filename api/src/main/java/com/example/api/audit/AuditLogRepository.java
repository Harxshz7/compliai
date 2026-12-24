package com.example.api.audit;

import java.util.List;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface AuditLogRepository extends TenantScopedRepository<AuditLog> {

    List<AuditLog> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<AuditLog> findByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtAsc(
            UUID tenantId, String entityType, UUID entityId);
}
