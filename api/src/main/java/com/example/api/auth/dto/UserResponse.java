package com.example.api.auth.dto;

import java.util.List;
import java.util.UUID;

public record UserResponse(
        UUID id,
        UUID tenantId,
        String email,
        String fullName,
        List<String> roles,
        String department) {
}
