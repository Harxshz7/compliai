package com.example.api.checklist;

import java.util.Set;

/** Values allowed by checklist_items_status_check. */
public final class ChecklistItemStatus {

    public static final String PENDING = "PENDING";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String COMPLETED = "COMPLETED";
    public static final String WAIVED = "WAIVED";

    public static final Set<String> ALL = Set.of(PENDING, IN_PROGRESS, COMPLETED, WAIVED);

    private ChecklistItemStatus() {
    }
}
