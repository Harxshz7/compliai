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

@RestController
@RequestMapping("/applications")
public class WorkflowController {

    private final WorkflowEngine workflowEngine;

    public WorkflowController(WorkflowEngine workflowEngine) {
        this.workflowEngine = workflowEngine;
    }

    @GetMapping
    public List<ApplicationResponse> list(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return workflowEngine.list(principal);
    }

    @GetMapping("/{id}")
    public ApplicationResponse get(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return workflowEngine.get(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse create(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateApplicationRequest request) {
        return workflowEngine.create(principal, request);
    }

    @PostMapping("/{id}/transitions")
    public ApplicationResponse transition(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @Valid @RequestBody TransitionRequest request) {
        return workflowEngine.transition(principal, id, request.toState(), request.comment());
    }
}
