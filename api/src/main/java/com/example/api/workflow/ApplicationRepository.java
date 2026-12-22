package com.example.api.workflow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.api.tenant.TenantScopedRepository;

public interface ApplicationRepository extends TenantScopedRepository<Application> {

    List<Application> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    /**
     * Applications past their SLA deadline that are not in a terminal state and
     * have not been reported yet. Runs without a tenant context in the monitor.
     */
    @Query("select a from Application a where a.slaDueAt is not null "
            + "and a.slaBreachedAt is null and a.slaDueAt < :now "
            + "and exists (select 1 from WorkflowState s "
            + "where s.id = a.currentStateId and s.terminal = false)")
    List<Application> findOverdue(@Param("now") Instant now);
}
