package com.example.api.workflow;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.audit.AuditService;
import com.example.api.business.BusinessNotFoundException;
import com.example.api.business.BusinessRepository;
import com.example.api.department.DepartmentAccess;
import com.example.api.security.AuthenticatedUser;

/**
 * State-machine workflow engine.
 * <p>
 * Configuration is read from the {@code workflow_definitions}, {@code states}
 * and {@code transitions} tables. Every transition runs, in order: illegal-edge
 * check, allowed-role check, guard checks, state update with the target state's
 * SLA timer, an audit log entry and an emitted domain event.
 */
@Service
public class WorkflowEngine {

    public static final String DEFAULT_WORKFLOW_CODE = "APPLICATION";

    private final WorkflowConfigService configService;
    private final ApplicationRepository applicationRepository;
    private final BusinessRepository businessRepository;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final WorkflowGuardRegistry guardRegistry;
    private final DepartmentAccess departmentAccess;
    private final Clock clock;

    public WorkflowEngine(WorkflowConfigService configService,
            ApplicationRepository applicationRepository,
            BusinessRepository businessRepository,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher,
            WorkflowGuardRegistry guardRegistry,
            DepartmentAccess departmentAccess,
            Clock clock) {
        this.configService = configService;
        this.applicationRepository = applicationRepository;
        this.businessRepository = businessRepository;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
        this.guardRegistry = guardRegistry;
        this.departmentAccess = departmentAccess;
        this.clock = clock;
    }

    @Transactional
    public ApplicationResponse create(AuthenticatedUser actor, CreateApplicationRequest request) {
        String title = request == null || request.title() == null ? "" : request.title().trim();
        if (title.isEmpty()) {
            throw new WorkflowValidationException("title", "Application title is required");
        }

        String workflowCode = request.workflowCode() == null || request.workflowCode().isBlank()
                ? DEFAULT_WORKFLOW_CODE
                : request.workflowCode().trim();
        WorkflowGraph graph;
        try {
            graph = configService.load(workflowCode);
        } catch (WorkflowDefinitionException ex) {
            throw new WorkflowValidationException("workflowCode", "Choose a configured workflow");
        }

        UUID tenantId = actor.tenantId();
        UUID businessId = request.businessId();
        if (businessId != null) {
            businessRepository.findByIdAndTenantId(businessId, tenantId)
                    .orElseThrow(() -> new BusinessNotFoundException(businessId));
        }

        WorkflowState initial = graph.initialState()
                .orElseThrow(() -> new WorkflowDefinitionException(
                        "Workflow '" + graph.definition().getCode() + "' has no initial state"));

        Instant now = clock.instant();
        Application application = new Application();
        application.setTenantId(tenantId);
        application.setWorkflowDefinitionId(graph.definition().getId());
        application.setBusinessId(businessId);
        application.setTitle(title);
        application.setCurrentStateId(initial.getId());
        application.setStateEnteredAt(now);
        application.setSlaDueAt(slaDue(initial, now));
        application.setCreatedBy(actor.userId());
        Application saved = applicationRepository.save(application);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("workflowCode", graph.definition().getCode());
        details.put("state", initial.getCode());
        details.put("title", saved.getTitle());
        if (saved.getBusinessId() != null) {
            details.put("businessId", saved.getBusinessId().toString());
        }
        auditService.record(tenantId, actor.userId(), "APPLICATION_CREATED",
                "application", saved.getId(), details);

        return ApplicationResponse.from(saved, graph, initial, now);
    }

    @Transactional
    public ApplicationResponse transition(AuthenticatedUser actor, UUID applicationId,
            String targetStateCode, String comment) {
        Application application = applicationRepository
                .findByIdAndTenantId(applicationId, actor.tenantId())
                .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        if (!departmentAccess.canAct(actor, application)) {
            throw new ApplicationNotFoundException(applicationId);
        }

        String normalizedTarget = targetStateCode == null
                ? ""
                : targetStateCode.trim().toUpperCase(Locale.ROOT);
        if (normalizedTarget.isEmpty()) {
            throw new WorkflowValidationException("toState", "Target state is required");
        }

        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState current = graph.requireState(application.getCurrentStateId());
        WorkflowState target = graph.findStateByCode(normalizedTarget)
                .orElseThrow(() -> new IllegalWorkflowTransitionException(
                        "Illegal transition from " + current.getCode() + " to " + normalizedTarget));
        WorkflowTransition transition = graph.requireTransition(current.getCode(), target.getCode());

        checkRole(transition, current, target, actor);
        checkGuards(transition, current, target, application, actor);

        Instant now = clock.instant();
        application.setCurrentStateId(target.getId());
        application.setStateEnteredAt(now);
        application.setSlaDueAt(slaDue(target, now));
        application.setSlaBreachedAt(null);
        Application saved = applicationRepository.save(application);

        String note = trimToNull(comment);
        String eventType = transition.getEventType();

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("workflowCode", graph.definition().getCode());
        details.put("transition", transition.getCode());
        details.put("eventType", eventType);
        details.put("fromState", current.getCode());
        details.put("toState", target.getCode());
        if (saved.getSlaDueAt() != null) {
            details.put("slaDueAt", saved.getSlaDueAt().toString());
        }
        if (note != null) {
            details.put("comment", note);
        }
        auditService.record(saved.getTenantId(), actor.userId(), "WORKFLOW_TRANSITION",
                "application", saved.getId(), details);

        eventPublisher.publishEvent(new WorkflowTransitionEvent(
                eventType,
                transition.getCode(),
                graph.definition().getCode(),
                saved.getId(),
                saved.getTenantId(),
                current.getCode(),
                target.getCode(),
                actor.userId(),
                actor.roles(),
                note,
                now));

        return ApplicationResponse.from(saved, graph, target, now);
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> list(AuthenticatedUser actor) {
        Instant now = clock.instant();
        Map<UUID, WorkflowGraph> graphs = new HashMap<>();
        List<ApplicationResponse> responses = new ArrayList<>();
        for (Application application : applicationRepository
                .findByTenantIdOrderByCreatedAtDesc(actor.tenantId())) {
            if (!departmentAccess.canView(actor, application)) {
                continue;
            }
            WorkflowGraph graph = graphs.computeIfAbsent(application.getWorkflowDefinitionId(),
                    configService::loadById);
            WorkflowState state = graph.requireState(application.getCurrentStateId());
            responses.add(ApplicationResponse.from(application, graph, state, now));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public ApplicationResponse get(AuthenticatedUser actor, UUID applicationId) {
        Application application = applicationRepository
                .findByIdAndTenantId(applicationId, actor.tenantId())
                .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        if (!departmentAccess.canView(actor, application)) {
            throw new ApplicationNotFoundException(applicationId);
        }
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState state = graph.requireState(application.getCurrentStateId());
        return ApplicationResponse.from(application, graph, state, clock.instant());
    }

    private void checkRole(WorkflowTransition transition, WorkflowState current,
            WorkflowState target, AuthenticatedUser actor) {
        List<String> allowedRoles = transition.getAllowedRoles();
        if (allowedRoles == null || allowedRoles.isEmpty()) {
            return;
        }
        Set<String> granted = actor.roles() == null
                ? Set.of()
                : actor.roles().stream()
                        .filter(role -> role != null)
                        .map(role -> role.trim().toUpperCase(Locale.ROOT))
                        .collect(java.util.stream.Collectors.toSet());
        boolean permitted = allowedRoles.stream()
                .filter(role -> role != null)
                .map(role -> role.trim().toUpperCase(Locale.ROOT))
                .anyMatch(granted::contains);
        if (!permitted) {
            throw new WorkflowRoleException(current.getCode(), target.getCode(),
                    allowedRoles, actor.roles() == null ? List.of() : actor.roles());
        }
    }

    private void checkGuards(WorkflowTransition transition, WorkflowState current,
            WorkflowState target, Application application, AuthenticatedUser actor) {
        List<String> configured = transition.getGuards();
        if (configured == null || configured.isEmpty()) {
            return;
        }
        WorkflowGuardContext context = new WorkflowGuardContext(
                actor.tenantId(), application, actor.userId(), Set.copyOf(actor.roles()));
        List<String> failures = new ArrayList<>();
        for (String guardCode : configured) {
            GuardResult result = guardRegistry.evaluate(guardCode, context);
            if (!result.allowed()) {
                String reason = result.reason() == null || result.reason().isBlank()
                        ? "guard failed"
                        : result.reason();
                failures.add(guardCode + ": " + reason);
            }
        }
        if (!failures.isEmpty()) {
            throw new WorkflowGuardException(current.getCode(), target.getCode(), failures);
        }
    }

    private static Instant slaDue(WorkflowState state, Instant now) {
        if (state.isTerminal() || state.getSlaHours() == null) {
            return null;
        }
        return now.plus(state.getSlaHours(), ChronoUnit.HOURS);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
