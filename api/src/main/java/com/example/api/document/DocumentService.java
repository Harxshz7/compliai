package com.example.api.document;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.example.api.audit.AuditService;
import com.example.api.checklist.ChecklistItemNotFoundException;
import com.example.api.checklist.ChecklistItemRepository;
import com.example.api.extraction.ExtractionJob;
import com.example.api.extraction.ExtractionJobQueue;
import com.example.api.security.AuthenticatedUser;

/**
 * Upload, list, download-link and soft-delete documents.
 * <ul>
 *   <li>Only PDF, JPG and PNG are accepted, up to 10 MB, checked against magic bytes.</li>
 *   <li>Storage keys are tenant-scoped and content-addressed: same bytes in the
 *       same tenant reuse one S3 object (SHA-256 dedupe).</li>
 *   <li>Re-uploading new content for the same checklist item and type creates
 *       version N+1 and marks the earlier active rows SUPERSEDED.</li>
 *   <li>Every action writes an {@code audit_logs} entry.</li>
 * </ul>
 */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final Map<String, String> ALLOWED_MIME = Map.of(
            "application/pdf", ".pdf",
            "image/jpeg", ".jpg",
            "image/png", ".png");

    private final DocumentRepository documentRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final DocumentStorage documentStorage;
    private final AuditService auditService;
    private final ExtractionJobQueue extractionJobQueue;

    public DocumentService(DocumentRepository documentRepository,
            ChecklistItemRepository checklistItemRepository,
            DocumentStorage documentStorage,
            AuditService auditService,
            ExtractionJobQueue extractionJobQueue) {
        this.documentRepository = documentRepository;
        this.checklistItemRepository = checklistItemRepository;
        this.documentStorage = documentStorage;
        this.auditService = auditService;
        this.extractionJobQueue = extractionJobQueue;
    }

    public record UploadOutcome(DocumentResponse document, boolean created) {
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public UploadOutcome upload(AuthenticatedUser actor, MultipartFile file,
            String type, UUID checklistItemId, LocalDate expiryDate) {
        UUID tenantId = actor.tenantId();
        Map<String, String> errors = new LinkedHashMap<>();

        String normalizedType = type == null ? "" : type.trim();
        if (normalizedType.isEmpty()) {
            errors.put("type", "Document type is required");
        } else if (normalizedType.length() > 100) {
            errors.put("type", "Document type must be 100 characters or fewer");
        }

        byte[] bytes = new byte[0];
        String mime = "";
        if (file == null) {
            errors.put("file", "Choose a file to upload");
        } else if (file.isEmpty()) {
            errors.put("file", "The file is empty");
        } else {
            try {
                bytes = file.getBytes();
            } catch (IOException ex) {
                errors.put("file", "Could not read the uploaded file");
            }
        }

        if (bytes.length > 0) {
            if (bytes.length > MAX_BYTES) {
                errors.put("file", "File must be 10 MB or smaller");
            }
            mime = normalizeMime(file == null ? null : file.getContentType());
            if (!ALLOWED_MIME.containsKey(mime)) {
                errors.put("file", "Only PDF, JPG and PNG files are allowed");
            } else if (!matchesMagicBytes(mime, bytes)) {
                errors.put("file", "File content does not match its type (PDF, JPG or PNG only)");
            }
        }
        if (!errors.isEmpty()) {
            throw new DocumentValidationException(errors);
        }

        if (checklistItemId != null
                && checklistItemRepository.findById(checklistItemId).isEmpty()) {
            throw new ChecklistItemNotFoundException(checklistItemId);
        }

        String sha256 = sha256Hex(bytes);

        // Identical content for the same item and type: return the existing row.
        Optional<Document> duplicate = documentRepository
                .findFirstByTenantIdAndSha256AndTypeAndChecklistItemIdAndStatusOrderByVersionDesc(
                        tenantId, sha256, normalizedType, checklistItemId, DocumentStatus.ACTIVE);
        if (duplicate.isPresent()) {
            Document existing = duplicate.get();
            Map<String, Object> details = auditDetails(existing);
            details.put("deduped", true);
            auditService.record(tenantId, actor.userId(), "DOCUMENT_UPLOADED",
                    "document", existing.getId(), details);
            if (DocumentVerificationStatus.PENDING.equals(existing.getVerificationStatus())) {
                enqueueAfterCommit(existing.getTenantId(), existing.getId());
            }
            return new UploadOutcome(DocumentResponse.from(existing), false);
        }

        String filename = safeFilename(file.getOriginalFilename(), ALLOWED_MIME.get(mime));
        int version = documentRepository
                .findTopByTenantIdAndChecklistItemIdAndTypeOrderByVersionDesc(
                        tenantId, checklistItemId, normalizedType)
                .map(previous -> previous.getVersion() + 1)
                .orElse(1);

        String storageKey = storageKey(tenantId, sha256, mime);
        if (!documentStorage.objectExists(storageKey)) {
            documentStorage.putObject(storageKey, bytes, mime);
        }

        // Supersede earlier active versions of the same item and type.
        List<Document> actives = documentRepository
                .findByTenantIdAndChecklistItemIdAndTypeAndStatus(
                        tenantId, checklistItemId, normalizedType, DocumentStatus.ACTIVE);
        for (Document previous : actives) {
            previous.setStatus(DocumentStatus.SUPERSEDED);
            documentRepository.save(previous);
        }

        Document document = new Document();
        document.setTenantId(tenantId);
        document.setChecklistItemId(checklistItemId);
        document.setType(normalizedType);
        document.setFilename(filename);
        document.setMime(mime);
        document.setSize((long) bytes.length);
        document.setSha256(sha256);
        document.setStorageKey(storageKey);
        document.setStatus(DocumentStatus.ACTIVE);
        document.setExpiryDate(expiryDate);
        document.setVersion(version);
        Document saved = documentRepository.save(document);

        Map<String, Object> details = auditDetails(saved);
        details.put("deduped", false);
        auditService.record(tenantId, actor.userId(), "DOCUMENT_UPLOADED",
                "document", saved.getId(), details);

        enqueueAfterCommit(tenantId, saved.getId());
        return new UploadOutcome(DocumentResponse.from(saved), true);
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<DocumentResponse> list(AuthenticatedUser actor, UUID checklistItemId) {
        return list(actor, checklistItemId, null);
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<DocumentResponse> list(AuthenticatedUser actor, UUID checklistItemId, String status) {
        UUID tenantId = actor.tenantId();
        String normalizedStatus = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        List<Document> documents;
        if (normalizedStatus.isEmpty() || DocumentStatus.ACTIVE.equals(normalizedStatus)) {
            documents = checklistItemId == null
                    ? documentRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(
                            tenantId, DocumentStatus.ACTIVE)
                    : documentRepository.findByTenantIdAndChecklistItemIdAndStatusOrderByCreatedAtDesc(
                            tenantId, checklistItemId, DocumentStatus.ACTIVE);
        } else if ("ALL".equals(normalizedStatus) || DocumentStatus.SUPERSEDED.equals(normalizedStatus)) {
            documents = checklistItemId == null
                    ? documentRepository.findByTenantIdAndStatusNotOrderByCreatedAtDesc(
                            tenantId, DocumentStatus.DELETED)
                    : documentRepository.findByTenantIdAndChecklistItemIdAndStatusNotOrderByCreatedAtDesc(
                            tenantId, checklistItemId, DocumentStatus.DELETED);
            if (DocumentStatus.SUPERSEDED.equals(normalizedStatus)) {
                documents = documents.stream()
                        .filter(doc -> DocumentStatus.SUPERSEDED.equals(doc.getStatus()))
                        .toList();
            }
        } else {
            throw new DocumentValidationException("status", "Choose ACTIVE, SUPERSEDED or ALL");
        }

        Map<String, Object> details = new LinkedHashMap<>();
        if (checklistItemId != null) {
            details.put("checklistItemId", checklistItemId.toString());
        }
        details.put("count", documents.size());
        auditService.record(tenantId, actor.userId(), "DOCUMENT_LISTED",
                "document", null, details);

        return documents.stream().map(DocumentResponse::from).toList();
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<DocumentResponse> versions(AuthenticatedUser actor, UUID id) {
        Document document = requireVisible(id);
        return documentRepository
                .findVersions(document.getTenantId(), document.getType(), document.getChecklistItemId())
                .stream()
                .map(DocumentResponse::from)
                .toList();
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public DocumentResponse linkChecklistItem(AuthenticatedUser actor, UUID id, UUID checklistItemId) {
        UUID tenantId = actor.tenantId();
        Document document = requireVisible(id);

        if (checklistItemId != null
                && checklistItemRepository.findById(checklistItemId).isEmpty()) {
            throw new ChecklistItemNotFoundException(checklistItemId);
        }

        document.setChecklistItemId(checklistItemId);
        Document saved = documentRepository.save(document);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("filename", saved.getFilename());
        details.put("version", saved.getVersion());
        if (checklistItemId != null) {
            details.put("checklistItemId", checklistItemId.toString());
        }
        auditService.record(tenantId, actor.userId(),
                checklistItemId == null ? "DOCUMENT_UNLINKED" : "DOCUMENT_LINKED",
                "document", saved.getId(), details);

        return DocumentResponse.from(saved);
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public DocumentDownloadResponse downloadLink(AuthenticatedUser actor, UUID id) {
        return signedLink(actor, id, false);
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public DocumentDownloadResponse previewLink(AuthenticatedUser actor, UUID id) {
        return signedLink(actor, id, true);
    }

    private DocumentDownloadResponse signedLink(AuthenticatedUser actor, UUID id, boolean inline) {
        UUID tenantId = actor.tenantId();
        Document document = requireVisible(id);

        DocumentStorage.SignedUrl signed =
                documentStorage.presignGet(document.getStorageKey(),
                        document.getFilename(), document.getMime(), inline);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("filename", document.getFilename());
        details.put("version", document.getVersion());
        details.put("expiresAt", signed.expiresAt().toString());
        auditService.record(tenantId, actor.userId(),
                inline ? "DOCUMENT_PREVIEW_LINK_CREATED" : "DOCUMENT_DOWNLOAD_LINK_CREATED",
                "document", document.getId(), details);

        return new DocumentDownloadResponse(
                signed.url(),
                signed.expiresAt(),
                documentStorage.presignTtlSeconds(),
                document.getFilename(),
                document.getMime());
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public void delete(AuthenticatedUser actor, UUID id) {
        UUID tenantId = actor.tenantId();
        Document document = documentRepository.findById(id)
                .filter(found -> !DocumentStatus.DELETED.equals(found.getStatus()))
                .orElseThrow(() -> new DocumentNotFoundException(id));

        document.setStatus(DocumentStatus.DELETED);
        documentRepository.save(document);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("filename", document.getFilename());
        details.put("version", document.getVersion());
        auditService.record(tenantId, actor.userId(), "DOCUMENT_DELETED",
                "document", document.getId(), details);
    }

    /** Enqueues extraction only after the upload transaction commits. */
    private void enqueueAfterCommit(UUID tenantId, UUID documentId) {
        Runnable submit = () -> {
            try {
                extractionJobQueue.enqueue(new ExtractionJob(documentId, tenantId));
            } catch (RuntimeException ex) {
                log.warn("Could not enqueue extraction for document {}: {}",
                        documentId, ex.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit.run();
                }
            });
        } else {
            submit.run();
        }
    }

    /** Tenant-scoped lookup via the repository's default findById override. */
    private Document requireVisible(UUID id) {
        return documentRepository.findById(id)
                .filter(found -> !DocumentStatus.DELETED.equals(found.getStatus()))
                .orElseThrow(() -> new DocumentNotFoundException(id));
    }

    private static String normalizeMime(String contentType) {
        if (contentType == null) {
            return "";
        }
        int semicolon = contentType.indexOf(';');
        String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean matchesMagicBytes(String mime, byte[] bytes) {
        return switch (mime) {
            case "application/pdf" -> startsWith(bytes, new byte[] { '%', 'P', 'D', 'F', '-' });
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "image/png" -> startsWith(bytes, new byte[] {
                    (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A });
            default -> false;
        };
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String safeFilename(String original, String extension) {
        if (original == null || original.isBlank()) {
            return "document" + extension;
        }
        String name = original.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (name.isEmpty()) {
            return "document" + extension;
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    /** Tenant prefix + content hash: never shared between tenants. */
    private static String storageKey(UUID tenantId, String sha256, String mime) {
        return "tenants/" + tenantId + "/documents/" + sha256 + ALLOWED_MIME.get(mime);
    }

    private Map<String, Object> auditDetails(Document document) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("type", document.getType());
        details.put("filename", document.getFilename());
        details.put("mime", document.getMime());
        details.put("size", document.getSize());
        details.put("sha256", document.getSha256());
        details.put("version", document.getVersion());
        details.put("storageKey", document.getStorageKey());
        if (document.getChecklistItemId() != null) {
            details.put("checklistItemId", document.getChecklistItemId().toString());
        }
        if (document.getExpiryDate() != null) {
            details.put("expiryDate", document.getExpiryDate().toString());
        }
        return details;
    }

}
