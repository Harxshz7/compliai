package com.example.api.security;

import java.util.List;
import java.util.UUID;

/**
 * Principal stored in the security context for access-token authenticated calls.
 */
public record AuthenticatedUser(UUID userId, UUID tenantId, String email, List<String> roles) {

    public AuthenticatedUser {
        roles = List.copyOf(roles);
    }
}
