package com.example.api.workflow;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface ApplicationDocumentRepository extends TenantScopedRepository<ApplicationDocument> {

    List<ApplicationDocument> findByTenantIdAndApplicationIdOrderByCreatedAtAsc(
            UUID tenantId, UUID applicationId);

    Optional<ApplicationDocument> findByTenantIdAndApplicationIdAndDocumentId(
            UUID tenantId, UUID applicationId, UUID documentId);
}
