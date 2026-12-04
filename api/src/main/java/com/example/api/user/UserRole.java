package com.example.api.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import com.example.api.security.TenantContext;

/**
 * Grants a role to a user within a tenant.
 */
@Entity
@Table(name = "user_roles")
@Filter(name = TenantContext.FILTER_NAME, condition = "tenant_id = :tenantId")
public class UserRole {

    @EmbeddedId
    private UserRoleId id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserRole() {
    }

    public UserRole(UserRoleId id, UUID tenantId) {
        this.id = id;
        this.tenantId = tenantId;
    }

    public UserRoleId getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
