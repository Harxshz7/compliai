package com.example.api.workflow;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.audit.AuditService;

/**
 * Watches the per-state SLA timer on applications. An application past its
 * deadline that is not in a terminal state is marked once, audited and
 * published as a {@link WorkflowSlaBreachedEvent}.
 */
@Service
public class WorkflowSlaMonitor {

    private final ApplicationRepository applicationRepository;
    private final WorkflowConfigService configService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public WorkflowSlaMonitor(ApplicationRepository applicationRepository,
            WorkflowConfigService configService,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.applicationRepository = applicationRepository;
        this.configService = configService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    @Scheduled(fixedDelayString = "${app.workflow.sla-check-interval-ms:60000}")
    public void checkBreaches() {
        Instant now = clock.instant();
        for (Application application : applicationRepository.findOverdue(now)) {
            application.setSlaBreachedAt(now);
            Application saved = applicationRepository.save(application);

            WorkflowGraph graph = configService.loadById(saved.getWorkflowDefinitionId());
            WorkflowState state = graph.requireState(saved.getCurrentStateId());

            Map<String, Object> details = new LinkedHashMap<>();
            details.put("workflowCode", graph.definition().getCode());
            details.put("state", state.getCode());
            details.put("slaDueAt", saved.getSlaDueAt().toString());
            auditService.record(saved.getTenantId(), null, "WORKFLOW_SLA_BREACHED",
                    "application", saved.getId(), details);

            eventPublisher.publishEvent(new WorkflowSlaBreachedEvent(
                    saved.getId(),
                    saved.getTenantId(),
                    state.getCode(),
                    saved.getSlaDueAt(),
                    now));
        }
    }

    @Transactional(readOnly = true)
    public List<Application> overdueApplications() {
        return applicationRepository.findOverdue(clock.instant());
    }
}
