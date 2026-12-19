package com.example.api.extraction;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.audit.AuditService;
import com.example.api.document.Document;
import com.example.api.document.DocumentRepository;
import com.example.api.document.DocumentStatus;
import com.example.api.document.DocumentStorage;
import com.example.api.document.DocumentTypes;
import com.example.api.document.DocumentVerificationStatus;

/**
 * Processes one extraction job: calls the AI service, verifies the result and
 * stores extracted fields, confidence, status and reasons on the document.
 */
@Service
public class DocumentExtractionProcessor {

    private final DocumentRepository documentRepository;
    private final DocumentStorage documentStorage;
    private final AiExtractionClient aiExtractionClient;
    private final DocumentVerifier documentVerifier;
    private final AuditService auditService;

    public DocumentExtractionProcessor(DocumentRepository documentRepository,
            DocumentStorage documentStorage,
            AiExtractionClient aiExtractionClient,
            DocumentVerifier documentVerifier,
            AuditService auditService) {
        this.documentRepository = documentRepository;
        this.documentStorage = documentStorage;
        this.aiExtractionClient = aiExtractionClient;
        this.documentVerifier = documentVerifier;
        this.auditService = auditService;
    }

    @Transactional
    public void process(ExtractionJob job) {
        Document document = documentRepository.findById(job.documentId()).orElse(null);
        if (document == null || DocumentStatus.DELETED.equals(document.getStatus())) {
            return;
        }
        if (DocumentVerificationStatus.VERIFIED.equals(document.getVerificationStatus())
                || DocumentVerificationStatus.APPROVED.equals(document.getVerificationStatus())
                || DocumentVerificationStatus.REJECTED.equals(document.getVerificationStatus())) {
            return;
        }

        document.setVerificationStatus(DocumentVerificationStatus.PROCESSING);
        documentRepository.save(document);

        String canonicalType = DocumentTypes.canonicalize(document.getType());
        Map<String, Object> fields;
        Map<String, Double> confidence;
        try {
            DocumentStorage.SignedUrl signed = documentStorage.presignGet(
                    document.getStorageKey(), document.getFilename(), document.getMime());
            AiExtractionClient.ExtractionResult result =
                    aiExtractionClient.extract(signed.url(), canonicalType);
            fields = result.fields();
            confidence = result.confidence();
        } catch (RuntimeException ex) {
            List<String> reasons = new ArrayList<>();
            reasons.add("extraction_failed: " + safeMessage(ex));
            document.setVerificationStatus(DocumentVerificationStatus.NEEDS_REVIEW);
            document.setVerificationReasons(reasons);
            documentRepository.save(document);

            Map<String, Object> details = new LinkedHashMap<>();
            details.put("docType", canonicalType);
            details.put("verificationStatus", DocumentVerificationStatus.NEEDS_REVIEW);
            details.put("reasons", reasons);
            auditService.record(document.getTenantId(), null, "DOCUMENT_EXTRACTION_FAILED",
                    "document", document.getId(), details);
            return;
        }

        document.setExtractedFields(fields);
        document.setConfidence(confidence);
        LocalDate extractedExpiry = parseDate(fields.get("expiry_date"));
        if (extractedExpiry != null) {
            document.setExpiryDate(extractedExpiry);
        }

        DocumentVerifier.VerificationResult verification =
                documentVerifier.verify(document, canonicalType, fields, confidence);
        document.setVerificationStatus(verification.status());
        document.setVerificationReasons(verification.reasons());
        Document saved = documentRepository.save(document);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("docType", canonicalType);
        details.put("verificationStatus", saved.getVerificationStatus());
        details.put("reasons", saved.getVerificationReasons());
        details.put("confidence", saved.getConfidence());
        auditService.record(saved.getTenantId(), null,
                DocumentVerificationStatus.VERIFIED.equals(saved.getVerificationStatus())
                        ? "DOCUMENT_VERIFIED"
                        : "DOCUMENT_NEEDS_REVIEW",
                "document", saved.getId(), details);
    }

    private static String safeMessage(RuntimeException ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    private static LocalDate parseDate(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value.toString().trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
