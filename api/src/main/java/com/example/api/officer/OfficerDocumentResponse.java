package com.example.api.officer;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One document attached to an application, with extracted data and a preview URL. */
public record OfficerDocumentResponse(
        UUID id,
        UUID documentId,
        String type,
        String filename,
        String mime,
        String verificationStatus,
        int version,
        LocalDate expiryDate,
        boolean autoAttached,
        String previewUrl,
        Instant previewExpiresAt,
        Map<String, Object> extractedFields,
        Map<String, Object> correctedFields,
        Map<String, Double> confidence,
        List<String> verificationReasons,
        String reviewComment) {
}
