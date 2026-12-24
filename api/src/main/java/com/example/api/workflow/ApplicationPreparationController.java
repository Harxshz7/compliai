package com.example.api.workflow;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.api.security.AuthenticatedUser;

/** Application preparation, pre-submit validation, submit and tracker endpoints. */
@RestController
@RequestMapping("/applications")
public class ApplicationPreparationController {

    private final ApplicationPreparationService preparationService;

    public ApplicationPreparationController(ApplicationPreparationService preparationService) {
        this.preparationService = preparationService;
    }

    @PostMapping("/from-checklist-item")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationDetailResponse createFromChecklistItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateFromChecklistItemRequest request) {
        return preparationService.createFromChecklistItem(principal, request);
    }

    @GetMapping("/{id}/detail")
    public ApplicationDetailResponse detail(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return preparationService.getDetail(principal, id);
    }

    @GetMapping("/{id}/validation-report")
    public ValidationReportResponse validationReport(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return preparationService.validationReport(principal, id);
    }

    @PostMapping("/{id}/submit")
    public ApplicationResponse submit(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) SubmitApplicationRequest request) {
        return preparationService.submit(principal, id,
                request == null ? null : request.comment());
    }

    @GetMapping("/{id}/timeline")
    public List<TimelineEntryResponse> timeline(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return preparationService.timeline(principal, id);
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationMessageResponse addComment(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @Valid @RequestBody ApplicationMessageRequest request) {
        return preparationService.addComment(principal, id, request.body());
    }

    @PostMapping("/{id}/query-responses")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationMessageResponse respondToQuery(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @Valid @RequestBody ApplicationMessageRequest request) {
        return preparationService.respondToQuery(principal, id, request.body());
    }
}
