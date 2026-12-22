package com.example.api.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.api.checklist.Checklist;
import com.example.api.checklist.ChecklistItem;
import com.example.api.checklist.ChecklistItemRepository;
import com.example.api.checklist.ChecklistRepository;
import com.example.api.document.Document;
import com.example.api.document.DocumentRepository;
import com.example.api.document.DocumentStatus;
import com.example.api.document.DocumentVerificationStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Passes when every checklist item of the application's business that requires
 * documents has at least one active document with verification status VERIFIED
 * or APPROVED. A business without a checklist, or an application without a
 * business, fails.
 */
@Component
public class AllRequiredDocumentsVerifiedGuard implements WorkflowGuard {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};

    private final ChecklistRepository checklistRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final DocumentRepository documentRepository;
    private final ObjectMapper objectMapper;

    public AllRequiredDocumentsVerifiedGuard(ChecklistRepository checklistRepository,
            ChecklistItemRepository checklistItemRepository,
            DocumentRepository documentRepository,
            ObjectMapper objectMapper) {
        this.checklistRepository = checklistRepository;
        this.checklistItemRepository = checklistItemRepository;
        this.documentRepository = documentRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public String code() {
        return ALL_REQUIRED_DOCUMENTS_VERIFIED;
    }

    @Override
    public GuardResult evaluate(WorkflowGuardContext context) {
        Application application = context.application();
        if (application == null || application.getBusinessId() == null) {
            return GuardResult.deny("Application is not linked to a business");
        }
        UUID tenantId = application.getTenantId();
        Checklist checklist = checklistRepository
                .findByBusinessIdAndTenantId(application.getBusinessId(), tenantId)
                .orElse(null);
        if (checklist == null) {
            return GuardResult.deny("Business has no compliance checklist");
        }

        List<String> missingForItems = new ArrayList<>();
        List<ChecklistItem> items = checklistItemRepository.findByChecklistId(checklist.getId());
        for (ChecklistItem item : items) {
            if (!requiresDocuments(item)) {
                continue;
            }
            List<Document> documents = documentRepository
                    .findByTenantIdAndChecklistItemIdAndStatusOrderByCreatedAtDesc(
                            tenantId, item.getId(), DocumentStatus.ACTIVE);
            boolean verified = documents.stream()
                    .anyMatch(AllRequiredDocumentsVerifiedGuard::isVerified);
            if (!verified) {
                missingForItems.add(item.getId().toString());
            }
        }

        if (!missingForItems.isEmpty()) {
            return GuardResult.deny(
                    "Required documents are not verified for " + missingForItems.size()
                            + " checklist item(s)");
        }
        return GuardResult.allow();
    }

    private static boolean isVerified(Document document) {
        String status = document.getVerificationStatus();
        return DocumentVerificationStatus.VERIFIED.equals(status)
                || DocumentVerificationStatus.APPROVED.equals(status);
    }

    private boolean requiresDocuments(ChecklistItem item) {
        String json = item.getRequiredDocuments();
        if (json == null || json.isBlank()) {
            return false;
        }
        try {
            List<String> documents = objectMapper.readValue(json, STRING_LIST);
            return documents != null
                    && documents.stream().anyMatch(value -> value != null && !value.isBlank());
        } catch (JsonProcessingException ex) {
            // Malformed configuration must not silently skip the requirement.
            return true;
        }
    }
}
