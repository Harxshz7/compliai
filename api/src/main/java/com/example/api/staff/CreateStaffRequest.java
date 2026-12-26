package com.example.api.staff;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Creates a staff account inside the caller's tenant. */
public record CreateStaffRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email")
        String email,

        @NotBlank(message = "Full name is required")
        @Size(max = 200, message = "Full name must be 200 characters or fewer")
        String fullName,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 200, message = "Password must be at least 8 characters")
        String password,

        @NotBlank(message = "Role is required")
        String role,

        String department) {
}
