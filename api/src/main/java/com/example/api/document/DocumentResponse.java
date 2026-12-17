package com.example.api.document;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DocumentResponse(
        UUID id,
        UUID checklistItemId,
        String type,
        String filename,
        String mime,
        long size,
        String sha256,
        String status,
        LocalDate expiryDate,
        int version,
        Instant createdAt,
        Instant updatedAt) {

    public static DocumentResponse from(Document document) {
        return new DocumentResponse(
                document.getId(),
                document.getChecklistItemId(),
                document.getType(),
                document.getFilename(),
                document.getMime(),
                document.getSize(),
                document.getSha256(),
                document.getStatus(),
                document.getExpiryDate(),
                document.getVersion(),
                document.getCreatedAt(),
                document.getUpdatedAt());
    }
}
