package com.example.api.officer;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** Assign several applications to one officer at once. */
public record BulkAssignRequest(
        @NotEmpty(message = "Choose at least one application")
        List<UUID> applicationIds,

        @NotNull(message = "Choose an officer")
        UUID officerId) {
}
