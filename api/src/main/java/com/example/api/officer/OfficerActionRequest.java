package com.example.api.officer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * One officer decision. {@code action} is START_REVIEW, APPROVE, REJECT or
 * RAISE_QUERY. REJECT and RAISE_QUERY need a {@code reasonCode} from the
 * template list, or a free-text {@code comment}.
 */
public record OfficerActionRequest(
        @NotBlank(message = "Choose an action")
        String action,

        @Size(max = 60, message = "Reason code must be 60 characters or fewer")
        String reasonCode,

        @Size(max = 1000, message = "Comment must be 1000 characters or fewer")
        String comment) {
}
