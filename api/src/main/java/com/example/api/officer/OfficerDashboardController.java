package com.example.api.officer;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.api.security.AuthenticatedUser;
import com.example.api.workflow.ApplicationResponse;

/** Officer dashboard endpoints: queue, review, actions, assignment and templates. */
@RestController
@RequestMapping("/officer")
public class OfficerDashboardController {

    private final OfficerDashboardService service;

    public OfficerDashboardController(OfficerDashboardService service) {
        this.service = service;
    }

    @GetMapping("/queue")
    public List<OfficerQueueItemResponse> queue(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return service.queue(principal);
    }

    @GetMapping("/assignees")
    public List<AssigneeResponse> assignees(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return service.assignees(principal);
    }

    @GetMapping("/reason-templates")
    public List<ReasonTemplateResponse> reasonTemplates() {
        return service.reasons();
    }

    @GetMapping("/applications/{id}/review")
    public OfficerReviewResponse review(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return service.review(principal, id);
    }

    @PostMapping("/applications/{id}/actions")
    public ApplicationResponse act(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @Valid @RequestBody OfficerActionRequest request) {
        return service.act(principal, id, request);
    }

    @PostMapping("/applications/bulk-assign")
    public BulkAssignResponse bulkAssign(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody BulkAssignRequest request) {
        return service.bulkAssign(principal, request);
    }
}
