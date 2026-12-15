package com.example.api.checklist;

import java.util.Optional;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface ChecklistRepository extends TenantScopedRepository<Checklist> {

    Optional<Checklist> findByBusinessIdAndTenantId(UUID businessId, UUID tenantId);
}
