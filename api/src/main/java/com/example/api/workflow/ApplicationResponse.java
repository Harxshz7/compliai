package com.example.api.workflow;

import java.time.Instant;
import java.util.UUID;

/** Public view of an application and its current workflow state and SLA timer. */
public record ApplicationResponse(
        UUID id,
        UUID tenantId,
        String workflowCode,
        UUID businessId,
        UUID checklistItemId,
        String title,
        String state,
        String stateName,
        boolean terminal,
        Instant stateEnteredAt,
        Instant slaDueAt,
        boolean slaOverdue,
        Instant slaBreachedAt,
        String department,
        UUID assignedOfficerId,
        Instant assignedAt,
        Instant createdAt,
        Instant updatedAt) {

    static ApplicationResponse from(Application application, WorkflowGraph graph,
            WorkflowState state, Instant now) {
        boolean overdue = !state.isTerminal()
                && application.getSlaDueAt() != null
                && application.getSlaDueAt().isBefore(now);
        return new ApplicationResponse(
                application.getId(),
                application.getTenantId(),
                graph.definition().getCode(),
                application.getBusinessId(),
                application.getChecklistItemId(),
                application.getTitle(),
                state.getCode(),
                state.getName(),
                state.isTerminal(),
                application.getStateEnteredAt(),
                application.getSlaDueAt(),
                overdue,
                application.getSlaBreachedAt(),
                application.getDepartment(),
                application.getAssignedOfficerId(),
                application.getAssignedAt(),
                application.getCreatedAt(),
                application.getUpdatedAt());
    }
}
