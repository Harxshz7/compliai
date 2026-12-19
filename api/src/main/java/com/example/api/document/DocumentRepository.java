package com.example.api.document;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.api.tenant.TenantScopedRepository;

public interface DocumentRepository extends TenantScopedRepository<Document> {

    List<Document> findByTenantIdAndStatusOrderByCreatedAtDesc(UUID tenantId, String status);

    List<Document> findByTenantIdAndChecklistItemIdAndStatusOrderByCreatedAtDesc(
            UUID tenantId, UUID checklistItemId, String status);

    List<Document> findByTenantIdAndStatusNotOrderByCreatedAtDesc(UUID tenantId, String status);

    List<Document> findByTenantIdAndVerificationStatusAndStatusNotOrderByCreatedAtAsc(
            UUID tenantId, String verificationStatus, String status);

    List<Document> findByTenantIdAndChecklistItemIdAndStatusNotOrderByCreatedAtDesc(
            UUID tenantId, UUID checklistItemId, String status);

    @Query("select d from Document d where d.tenantId = :tenantId and d.type = :type "
            + "and ((:checklistItemId is null and d.checklistItemId is null) "
            + "or d.checklistItemId = :checklistItemId) and d.status <> 'DELETED' "
            + "order by d.version desc")
    List<Document> findVersions(@Param("tenantId") UUID tenantId,
            @Param("type") String type,
            @Param("checklistItemId") UUID checklistItemId);

    List<Document> findByTenantIdAndChecklistItemIdAndTypeAndStatus(
            UUID tenantId, UUID checklistItemId, String type, String status);

    Optional<Document> findFirstByTenantIdAndSha256AndTypeAndChecklistItemIdAndStatusOrderByVersionDesc(
            UUID tenantId, String sha256, String type, UUID checklistItemId, String status);

    Optional<Document> findTopByTenantIdAndChecklistItemIdAndTypeOrderByVersionDesc(
            UUID tenantId, UUID checklistItemId, String type);
}
