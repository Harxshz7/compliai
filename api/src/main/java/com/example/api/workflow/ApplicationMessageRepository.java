package com.example.api.workflow;

import java.util.List;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface ApplicationMessageRepository extends TenantScopedRepository<ApplicationMessage> {

    List<ApplicationMessage> findByTenantIdAndApplicationIdOrderByCreatedAtAsc(
            UUID tenantId, UUID applicationId);
}
