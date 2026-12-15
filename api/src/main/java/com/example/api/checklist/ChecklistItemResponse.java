package com.example.api.checklist;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ChecklistItemResponse(
        UUID id,
        UUID ruleId,
        String ruleCode,
        String title,
        String description,
        String status,
        LocalDate dueDate,
        List<String> requiredDocuments,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt) {
}
