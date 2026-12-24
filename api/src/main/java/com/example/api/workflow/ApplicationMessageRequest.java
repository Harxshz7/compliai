package com.example.api.workflow;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of the comment and query-response endpoints. */
public record ApplicationMessageRequest(
        @NotBlank(message = "Write a message first")
        @Size(max = 2000, message = "Message must be 2000 characters or fewer")
        String body) {
}
