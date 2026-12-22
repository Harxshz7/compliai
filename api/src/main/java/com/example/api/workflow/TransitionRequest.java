package com.example.api.workflow;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TransitionRequest(
        @NotBlank(message = "Target state is required")
        @Size(max = 60, message = "Target state must be 60 characters or fewer")
        String toState,

        @Size(max = 1000, message = "Comment must be 1000 characters or fewer")
        String comment) {
}
