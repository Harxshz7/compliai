package com.example.api.officer;

import java.util.UUID;

/** A staff member an application can be assigned to. */
public record AssigneeResponse(
        UUID id,
        String fullName,
        String email,
        String department,
        String departmentLabel) {
}
