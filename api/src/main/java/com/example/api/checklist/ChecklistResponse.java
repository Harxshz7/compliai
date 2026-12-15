package com.example.api.checklist;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChecklistResponse(
        UUID id,
        UUID businessId,
        Instant createdAt,
        Instant updatedAt,
        List<ChecklistItemResponse> items) {
}
