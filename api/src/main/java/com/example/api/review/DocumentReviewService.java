package com.example.api.review;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.audit.AuditService;
import com.example.api.document.Document;
import com.example.api.document.DocumentNotFoundException;
import com.example.api.document.DocumentRepository;
import com.example.api.document.DocumentResponse;
import com.example.api.document.DocumentStatus;
import com.example.api.document.DocumentValidationException;
import com.example.api.document.DocumentVerificationStatus;
import com.example.api.security.AuthenticatedUser;

/** Review queue listing and human review actions (approve, reject, correct). */
@Service
public class DocumentReviewService {

    private final DocumentRepository documentRepository;
    private final DocumentLabelRepository documentLabelRepository;
    private final AuditService auditService;

    public DocumentReviewService(DocumentRepository documentRepository,
            DocumentLabelRepository documentLabelRepository,
            AuditService auditService) {
        this.documentRepository = documentRepository;
        this.documentLabelRepository = documentLabelRepository;
        this.auditService = auditService;
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<DocumentResponse> reviewQueue(AuthenticatedUser actor) {
        UUID tenantId = actor.tenantId();
        List<Document> documents = documentRepository
                .findByTenantIdAndVerificationStatusAndStatusNotOrderByCreatedAtAsc(
                        tenantId, DocumentVerificationStatus.NEEDS_REVIEW, DocumentStatus.DELETED);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("count", documents.size());
        auditService.record(tenantId, actor.userId(), "REVIEW_QUEUE_VIEWED",
                "document", null, details);

        return documents.stream().map(DocumentResponse::from).toList();
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public DocumentResponse review(AuthenticatedUser actor, UUID documentId, ReviewRequest request) {
        UUID tenantId = actor.tenantId();
        Document document = documentRepository.findById(documentId)
                .filter(found -> !DocumentStatus.DELETED.equals(found.getStatus()))
                .orElseThrow(() -> new DocumentNotFoundException(documentId));

        String action = request == null || request.action() == null
                ? ""
                : request.action().trim().toUpperCase(Locale.ROOT);
        if (action.isEmpty()) {
            throw new DocumentValidationException("action", "Choose APPROVE, REJECT or CORRECT");
        }
        if (DocumentVerificationStatus.PENDING.equals(document.getVerificationStatus())
                || DocumentVerificationStatus.PROCESSING.equals(document.getVerificationStatus())) {
            throw new DocumentValidationException("status",
                    "Document extraction is still in progress");
        }

        String previousStatus = document.getVerificationStatus();
        String comment = trimToNull(request.comment());
        String auditAction;
        DocumentLabel label = null;
        Map<String, Object> corrected = null;

        switch (action) {
            case "APPROVE" -> {
                document.setVerificationStatus(DocumentVerificationStatus.APPROVED);
                auditAction = "DOCUMENT_REVIEW_APPROVED";
            }
            case "REJECT" -> {
                document.setVerificationStatus(DocumentVerificationStatus.REJECTED);
                auditAction = "DOCUMENT_REVIEW_REJECTED";
            }
            case "CORRECT" -> {
                corrected = validateCorrections(request.fields());
                Map<String, Object> merged = new LinkedHashMap<>();
                if (document.getExtractedFields() != null) {
                    merged.putAll(document.getExtractedFields());
                }
                merged.putAll(corrected);

                label = new DocumentLabel();
                label.setTenantId(tenantId);
                label.setDocumentId(document.getId());
                label.setDocType(document.getType());
                label.setLabelledFields(merged);
                label.setOriginalFields(document.getExtractedFields());
                label.setConfidence(document.getConfidence());
                label.setComment(comment);
                label.setLabelledBy(actor.userId());
                documentLabelRepository.save(label);

                document.setExtractedFields(merged);
                document.setCorrectedFields(corrected);
                document.setVerificationStatus(DocumentVerificationStatus.APPROVED);
                auditAction = "DOCUMENT_REVIEW_CORRECTED";
            }
            default -> throw new DocumentValidationException(
                    "action", "Choose APPROVE, REJECT or CORRECT");
        }

        document.setReviewComment(comment);
        document.setReviewedBy(actor.userId());
        document.setReviewedAt(Instant.now());
        Document saved = documentRepository.save(document);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("action", action);
        details.put("verificationStatus", saved.getVerificationStatus());
        details.put("previousVerificationStatus", previousStatus);
        if (comment != null) {
            details.put("comment", comment);
        }
        if (label != null) {
            details.put("labelId", label.getId().toString());
            details.put("correctedFields", corrected);
        }
        auditService.record(tenantId, actor.userId(), auditAction,
                "document", saved.getId(), details);

        return DocumentResponse.from(saved);
    }

    private static Map<String, Object> validateCorrections(Map<String, Object> fields) {
        if (fields == null || fields.isEmpty()) {
            throw new DocumentValidationException("fields", "Provide corrected fields");
        }
        Map<String, Object> cleaned = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : fields.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            if (key.isEmpty()) {
                throw new DocumentValidationException("fields", "Field names must not be blank");
            }
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> || value instanceof List<?>) {
                throw new DocumentValidationException("fields",
                        "Field '" + key + "' must be a single value");
            }
            cleaned.put(key, value);
        }
        return cleaned;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
