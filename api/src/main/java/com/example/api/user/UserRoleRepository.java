package com.example.api.user;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRoleRepository extends JpaRepository<UserRole, UserRoleId> {

    List<UserRole> findByIdUserId(UUID userId);

    List<UserRole> findByTenantId(UUID tenantId);

    /**
     * Role codes for a user, with the tenant predicate written out explicitly so
     * the lookup is safe even when it runs outside a tenant context (login).
     */
    @Query("""
            select r.code from UserRole ur join Role r on r.id = ur.id.roleId
            where ur.id.userId = :userId and ur.tenantId = :tenantId
            """)
    List<String> findRoleCodes(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId);
}
