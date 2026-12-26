package com.example.api.officer;

import java.time.Instant;
import java.util.UUID;

/** One item of an officer's assigned queue, with its SLA timer. */
public record OfficerQueueItemResponse(
        UUID id,
        String title,
        String businessName,
        String department,
        String departmentLabel,
        String checklistItemTitle,
        String state,
        String stateName,
        Instant stateEnteredAt,
        Instant slaDueAt,
        boolean slaOverdue,
        Long minutesRemaining,
        UUID assignedOfficerId,
        String assignedOfficerName,
        Instant assignedAt,
        int documentCount,
        Instant updatedAt) {
}
