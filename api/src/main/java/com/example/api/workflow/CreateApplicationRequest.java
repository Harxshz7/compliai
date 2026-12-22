package com.example.api.workflow;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateApplicationRequest(
        @NotBlank(message = "Application title is required")
        @Size(max = 200, message = "Application title must be 200 characters or fewer")
        String title,

        UUID businessId,

        @Size(max = 60, message = "Workflow code must be 60 characters or fewer")
        String workflowCode) {
}
