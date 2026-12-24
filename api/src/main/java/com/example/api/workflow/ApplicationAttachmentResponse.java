package com.example.api.workflow;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.api.document.Document;

/** One verified document attached to an application. */
public record ApplicationAttachmentResponse(
        UUID id,
        UUID documentId,
        String type,
        String filename,
        String mime,
        String verificationStatus,
        int version,
        LocalDate expiryDate,
        Instant attachedAt,
        boolean autoAttached) {

    public static ApplicationAttachmentResponse from(ApplicationDocument attachment, Document document) {
        return new ApplicationAttachmentResponse(
                attachment.getId(),
                attachment.getDocumentId(),
                document.getType(),
                document.getFilename(),
                document.getMime(),
                document.getVerificationStatus(),
                document.getVersion(),
                document.getExpiryDate(),
                attachment.getCreatedAt(),
                attachment.isAutoAttached());
    }
}
