package com.example.api.document;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.api.tenant.TenantScopedRepository;

public interface DocumentRepository extends TenantScopedRepository<Document> {

    List<Document> findByTenantIdAndStatusOrderByCreatedAtDesc(UUID tenantId, String status);

    List<Document> findByTenantIdAndChecklistItemIdAndStatusOrderByCreatedAtDesc(
            UUID tenantId, UUID checklistItemId, String status);

    List<Document> findByTenantIdAndChecklistItemIdAndTypeAndStatus(
            UUID tenantId, UUID checklistItemId, String type, String status);

    Optional<Document> findFirstByTenantIdAndSha256AndTypeAndChecklistItemIdAndStatusOrderByVersionDesc(
            UUID tenantId, String sha256, String type, UUID checklistItemId, String status);

    Optional<Document> findTopByTenantIdAndChecklistItemIdAndTypeOrderByVersionDesc(
            UUID tenantId, UUID checklistItemId, String type);
}
