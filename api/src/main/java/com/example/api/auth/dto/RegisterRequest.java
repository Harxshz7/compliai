package com.example.api.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Creates a tenant and its first user, who is granted BUSINESS_OWNER.
 */
public record RegisterRequest(
        @NotBlank @Size(max = 120) String tenantName,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 100) String password) {
}
