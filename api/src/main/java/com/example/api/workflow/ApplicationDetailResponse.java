package com.example.api.workflow;

import java.util.List;

/** Full preparation view of one application. */
public record ApplicationDetailResponse(
        ApplicationResponse application,
        String businessName,
        String checklistItemTitle,
        String checklistItemRuleCode,
        List<String> requiredDocuments,
        List<ApplicationAttachmentResponse> attachedDocuments) {
}
