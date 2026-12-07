package com.example.api.business;

import java.util.List;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface BusinessRepository extends TenantScopedRepository<Business> {

    List<Business> findByTenantId(UUID tenantId);

    List<Business> findByTenantIdOrderByNameAsc(UUID tenantId);
}
