package com.example.api.review;

import java.util.List;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface DocumentLabelRepository extends TenantScopedRepository<DocumentLabel> {

    List<DocumentLabel> findByTenantIdAndDocumentIdOrderByCreatedAtDesc(UUID tenantId, UUID documentId);
}
