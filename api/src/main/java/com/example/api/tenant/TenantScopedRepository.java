package com.example.api.tenant;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import com.example.api.security.TenantContext;

/**
 * Base repository for entities that carry {@code tenant_id}.
 * <p>
 * Hibernate filters apply to queries but not to direct entity loads by id, so
 * {@link #findById(Object)} is overridden to require a tenant context and add
 * the tenant predicate explicitly. That keeps by-id access from leaking across
 * tenants.
 */
@NoRepositoryBean
public interface TenantScopedRepository<T> extends JpaRepository<T, UUID> {

    @Override
    default Optional<T> findById(UUID id) {
        return findByIdAndTenantId(id, TenantContext.requireTenantId());
    }

    Optional<T> findByIdAndTenantId(UUID id, UUID tenantId);
}
