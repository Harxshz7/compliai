package com.example.api.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    List<AppUser> findByTenantId(UUID tenantId);

    Optional<AppUser> findByTenantIdAndEmail(UUID tenantId, String email);

    /**
     * Login lookup. Emails are globally unique (see V2), so this is only
     * unambiguous outside a tenant context, which is where login runs.
     */
    Optional<AppUser> findByEmailIgnoreCase(String email);

    Optional<AppUser> findByIdAndTenantId(UUID id, UUID tenantId);
}
