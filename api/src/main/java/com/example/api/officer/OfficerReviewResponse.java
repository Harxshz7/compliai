package com.example.api.officer;

import java.util.List;

import com.example.api.workflow.ApplicationResponse;
import com.example.api.workflow.TimelineEntryResponse;

/** Review view: extracted data next to the document, plus the tracker timeline. */
public record OfficerReviewResponse(
        ApplicationResponse application,
        String businessName,
        String businessSector,
        String businessGstin,
        String businessPan,
        String businessState,
        String businessDistrict,
        String checklistItemTitle,
        String checklistItemRuleCode,
        List<String> requiredDocuments,
        List<OfficerDocumentResponse> documents,
        List<TimelineEntryResponse> timeline,
        List<String> availableActions) {
}
