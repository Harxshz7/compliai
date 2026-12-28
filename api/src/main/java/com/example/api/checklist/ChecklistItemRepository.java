package com.example.api.checklist;

import java.util.List;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface ChecklistItemRepository extends TenantScopedRepository<ChecklistItem> {

    List<ChecklistItem> findByChecklistId(UUID checklistId);

    List<ChecklistItem> findByTenantId(UUID tenantId);
}
