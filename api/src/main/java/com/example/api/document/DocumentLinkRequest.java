package com.example.api.document;

import java.util.UUID;

/** Body of PATCH /documents/{id}: link to a checklist item, or null to unlink. */
public record DocumentLinkRequest(UUID checklistItemId) {
}
