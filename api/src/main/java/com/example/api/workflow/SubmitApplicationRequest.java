package com.example.api.workflow;

import jakarta.validation.constraints.Size;

/** Optional body of POST /applications/{id}/submit. */
public record SubmitApplicationRequest(
        @Size(max = 1000, message = "Comment must be 1000 characters or fewer")
        String comment) {
}
