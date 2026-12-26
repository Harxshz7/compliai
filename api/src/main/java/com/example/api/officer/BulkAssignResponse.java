package com.example.api.officer;

import java.util.List;
import java.util.UUID;

/** Result of a bulk assignment. */
public record BulkAssignResponse(
        int assignedCount,
        UUID officerId,
        String officerName,
        List<UUID> applicationIds) {
}
