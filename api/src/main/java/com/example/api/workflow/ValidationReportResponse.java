package com.example.api.workflow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pre-submit validation report for an application. */
public record ValidationReportResponse(
        UUID applicationId,
        String state,
        boolean ready,
        boolean canSubmit,
        Instant generatedAt,
        List<ValidationCheck> checks,
        List<RequirementStatus> requirements) {

    public record ValidationCheck(
            String code,
            String label,
            boolean passed,
            String message) {
    }

    public record RequirementStatus(
            UUID checklistItemId,
            String title,
            String ruleCode,
            List<String> requiredDocuments,
            boolean satisfied,
            List<DocumentSummary> verifiedDocuments) {
    }

    public record DocumentSummary(
            UUID id,
            String filename,
            String type,
            String verificationStatus) {
    }
}
