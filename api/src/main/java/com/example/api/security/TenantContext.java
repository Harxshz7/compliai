package com.example.api.security;

import java.util.UUID;

/**
 * The tenant of the current request, populated from the JWT by
 * {@link JwtAuthenticationFilter} and cleared when the request ends.
 */
public final class TenantContext {

    /** Name shared by every {@code @Filter} on a tenant-scoped entity. */
    public static final String FILTER_NAME = "tenantFilter";

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UUID tenantId) {
        CURRENT.set(tenantId);
    }

    public static UUID getTenantId() {
        return CURRENT.get();
    }

    public static UUID requireTenantId() {
        UUID tenantId = CURRENT.get();
        if (tenantId == null) {
            throw new IllegalStateException("No tenant in context");
        }
        return tenantId;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
