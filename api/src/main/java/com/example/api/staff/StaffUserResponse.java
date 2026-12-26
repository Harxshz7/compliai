package com.example.api.staff;

import java.util.List;
import java.util.UUID;

/** One staff account of the caller's tenant. */
public record StaffUserResponse(
        UUID id,
        String email,
        String fullName,
        List<String> roles,
        String department,
        String status) {
}
