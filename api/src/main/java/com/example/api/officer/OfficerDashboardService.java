package com.example.api.officer;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.api.audit.AuditService;
import com.example.api.business.Business;
import com.example.api.business.BusinessRepository;
import com.example.api.checklist.ChecklistItem;
import com.example.api.checklist.ChecklistItemRepository;
import com.example.api.department.Department;
import com.example.api.department.DepartmentAccess;
import com.example.api.document.Document;
import com.example.api.document.DocumentRepository;
import com.example.api.document.DocumentStorage;
import com.example.api.rule.Rule;
import com.example.api.rule.RuleRepository;
import com.example.api.security.AuthenticatedUser;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;
import com.example.api.user.UserRoleRepository;
import com.example.api.workflow.Application;
import com.example.api.workflow.ApplicationDocument;
import com.example.api.workflow.ApplicationDocumentRepository;
import com.example.api.workflow.ApplicationNotFoundException;
import com.example.api.workflow.ApplicationPreparationService;
import com.example.api.workflow.ApplicationRepository;
import com.example.api.workflow.ApplicationResponse;
import com.example.api.workflow.TimelineEntryResponse;
import com.example.api.workflow.WorkflowConfigService;
import com.example.api.workflow.WorkflowEngine;
import com.example.api.workflow.WorkflowGraph;
import com.example.api.workflow.WorkflowState;
import com.example.api.workflow.WorkflowTransition;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Officer dashboard: the assigned queue, the review view with extracted data,
 * the approve/reject/raise-query actions and bulk assignment for department
 * heads. Every query is scoped to the caller's department.
 */
@Service
public class OfficerDashboardService {

    private static final Logger log = LoggerFactory.getLogger(OfficerDashboardService.class);

    static final Set<String> QUEUE_STATES =
            Set.of("SUBMITTED", "UNDER_REVIEW", "RESUBMITTED");

    private static final List<String> ACTION_ORDER =
            List.of("START_REVIEW", "APPROVE", "REJECT", "RAISE_QUERY");

    private static final List<ReasonTemplateResponse> REASONS = List.of(
            new ReasonTemplateResponse("MISSING_DOCUMENT", "Document missing",
                    "A required document is missing from the application."),
            new ReasonTemplateResponse("UNREADABLE_DOCUMENT", "Document unreadable",
                    "The uploaded document is not clear enough to read. Upload a legible copy."),
            new ReasonTemplateResponse("DOCUMENT_EXPIRED", "Document expired",
                    "A submitted document has expired. Upload a current version."),
            new ReasonTemplateResponse("DETAILS_MISMATCH", "Details do not match",
                    "The details on the document do not match the application."),
            new ReasonTemplateResponse("ADDRESS_MISMATCH", "Address does not match",
                    "The registered address does not match the address on the document."),
            new ReasonTemplateResponse("SIGNATURE_MISSING", "Signature missing",
                    "The document is not signed. Upload a signed copy."),
            new ReasonTemplateResponse("OTHER", "Other reason", ""));

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};

    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final BusinessRepository businessRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final RuleRepository ruleRepository;
    private final DocumentRepository documentRepository;
    private final DocumentStorage documentStorage;
    private final AppUserRepository appUserRepository;
    private final UserRoleRepository userRoleRepository;
    private final WorkflowConfigService configService;
    private final WorkflowEngine workflowEngine;
    private final ApplicationPreparationService preparationService;
    private final DepartmentAccess departmentAccess;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OfficerDashboardService(ApplicationRepository applicationRepository,
            ApplicationDocumentRepository applicationDocumentRepository,
            BusinessRepository businessRepository,
            ChecklistItemRepository checklistItemRepository,
            RuleRepository ruleRepository,
            DocumentRepository documentRepository,
            DocumentStorage documentStorage,
            AppUserRepository appUserRepository,
            UserRoleRepository userRoleRepository,
            WorkflowConfigService configService,
            WorkflowEngine workflowEngine,
            ApplicationPreparationService preparationService,
            DepartmentAccess departmentAccess,
            AuditService auditService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.applicationRepository = applicationRepository;
        this.applicationDocumentRepository = applicationDocumentRepository;
        this.businessRepository = businessRepository;
        this.checklistItemRepository = checklistItemRepository;
        this.ruleRepository = ruleRepository;
        this.documentRepository = documentRepository;
        this.documentStorage = documentStorage;
        this.appUserRepository = appUserRepository;
        this.userRoleRepository = userRoleRepository;
        this.configService = configService;
        this.workflowEngine = workflowEngine;
        this.preparationService = preparationService;
        this.departmentAccess = departmentAccess;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    // ------------------------------------------------------------------- queue

    @PreAuthorize("hasAnyRole('OFFICER', 'DEPT_HEAD', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<OfficerQueueItemResponse> queue(AuthenticatedUser actor) {
        AppUser staff = requireStaff(actor);
        Map<UUID, String> names = userNames(actor.tenantId());
        Instant now = clock.instant();

        List<OfficerQueueItemResponse> items = new ArrayList<>();
        for (Application application : applicationRepository
                .findByTenantIdOrderByCreatedAtDesc(actor.tenantId())) {
            if (!isInQueue(application)) {
                continue;
            }
            if (!departmentAccess.canView(actor, application)) {
                continue;
            }
            if (isOfficer(actor)
                    && !actor.userId().equals(application.getAssignedOfficerId())) {
                continue;
            }
            items.add(queueItem(application, names, now));
        }

        items.sort(Comparator
                .comparing(OfficerQueueItemResponse::slaOverdue).reversed()
                .thenComparing(OfficerQueueItemResponse::slaDueAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(OfficerQueueItemResponse::stateEnteredAt,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        if (staff.getDepartment() == null && !hasRole(actor, "ADMIN")) {
            return List.of();
        }
        return items;
    }

    // ------------------------------------------------------------------ review

    @PreAuthorize("hasAnyRole('OFFICER', 'DEPT_HEAD', 'ADMIN')")
    @Transactional(readOnly = true)
    public OfficerReviewResponse review(AuthenticatedUser actor, UUID applicationId) {
        Application application = requireViewable(actor, applicationId);
        ApplicationResponse view = workflowEngine.get(actor, applicationId);
        UUID tenantId = application.getTenantId();

        Business business = application.getBusinessId() == null
                ? null
                : businessRepository
                        .findByIdAndTenantId(application.getBusinessId(), tenantId)
                        .orElse(null);

        String checklistItemTitle = null;
        String checklistItemRuleCode = null;
        List<String> requiredDocuments = List.of();
        if (application.getChecklistItemId() != null) {
            Optional<ChecklistItem> itemOpt = checklistItemRepository
                    .findByIdAndTenantId(application.getChecklistItemId(), tenantId);
            if (itemOpt.isPresent()) {
                ChecklistItem item = itemOpt.get();
                requiredDocuments = parseDocuments(item.getRequiredDocuments());
                Rule rule = ruleRepository.findById(item.getRuleId()).orElse(null);
                if (rule != null) {
                    checklistItemTitle = rule.getTitle();
                    checklistItemRuleCode = rule.getCode();
                }
            }
        }

        List<OfficerDocumentResponse> documents = new ArrayList<>();
        for (ApplicationDocument attachment : applicationDocumentRepository
                .findByTenantIdAndApplicationIdOrderByCreatedAtAsc(tenantId, applicationId)) {
            documentRepository.findByIdAndTenantId(attachment.getDocumentId(), tenantId)
                    .ifPresent(document -> documents.add(
                            reviewDocument(attachment, document)));
        }

        List<TimelineEntryResponse> timeline = preparationService.timeline(actor, applicationId);

        return new OfficerReviewResponse(
                view,
                business == null ? null : business.getName(),
                business == null ? null : business.getSector(),
                business == null ? null : business.getGstin(),
                business == null ? null : business.getPan(),
                business == null ? null : business.getState(),
                business == null ? null : business.getDistrict(),
                checklistItemTitle,
                checklistItemRuleCode,
                requiredDocuments,
                documents,
                timeline,
                availableActions(actor, application));
    }

    // ----------------------------------------------------------------- actions

    @PreAuthorize("hasAnyRole('OFFICER', 'DEPT_HEAD', 'ADMIN')")
    @Transactional
    public ApplicationResponse act(AuthenticatedUser actor, UUID applicationId,
            OfficerActionRequest request) {
        Application application = requireActionable(actor, applicationId);
        String action = request.action().trim().toUpperCase(Locale.ROOT);
        String note = trimToNull(request.comment());

        String target;
        String composed;
        switch (action) {
            case "START_REVIEW" -> {
                target = "UNDER_REVIEW";
                composed = note;
            }
            case "APPROVE" -> {
                target = "APPROVED";
                composed = note;
            }
            case "REJECT" -> {
                target = "REJECTED";
                composed = composeReason(request.reasonCode(), note);
                requireReason(composed, "A reason is required to reject an application");
            }
            case "RAISE_QUERY" -> {
                target = "QUERY_RAISED";
                composed = composeReason(request.reasonCode(), note);
                requireReason(composed, "A reason is required to raise a query");
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose START_REVIEW, APPROVE, REJECT or RAISE_QUERY");
        }

        return workflowEngine.transition(actor, application.getId(), target, composed);
    }

    // -------------------------------------------------------------- assignment

    @PreAuthorize("hasAnyRole('DEPT_HEAD', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<AssigneeResponse> assignees(AuthenticatedUser actor) {
        AppUser staff = requireStaff(actor);
        String department = isAdmin(actor) ? null : staff.getDepartment();
        if (!isAdmin(actor) && department == null) {
            return List.of();
        }

        List<AssigneeResponse> assignees = new ArrayList<>();
        for (AppUser user : appUserRepository.findByTenantId(actor.tenantId())) {
            if (!userRoleRepository.findRoleCodes(user.getId(), actor.tenantId())
                    .contains("OFFICER")) {
                continue;
            }
            if (department != null && !department.equals(user.getDepartment())) {
                continue;
            }
            assignees.add(new AssigneeResponse(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    user.getDepartment(),
                    Department.labelFor(user.getDepartment())));
        }
        assignees.sort(Comparator.comparing(AssigneeResponse::fullName,
                Comparator.nullsLast(String::compareToIgnoreCase)));
        return assignees;
    }

    @PreAuthorize("hasAnyRole('DEPT_HEAD', 'ADMIN')")
    @Transactional
    public BulkAssignResponse bulkAssign(AuthenticatedUser actor, BulkAssignRequest request) {
        AppUser staff = requireStaff(actor);
        AppUser officer = appUserRepository
                .findByIdAndTenantId(request.officerId(), actor.tenantId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Officer not found"));

        List<String> officerRoles =
                userRoleRepository.findRoleCodes(officer.getId(), actor.tenantId());
        if (!officerRoles.contains("OFFICER")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Applications can only be assigned to an officer");
        }

        if (!isAdmin(actor)) {
            if (staff.getDepartment() == null
                    || !staff.getDepartment().equals(officer.getDepartment())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Choose an officer from your department");
            }
        }

        List<Application> applications = new ArrayList<>();
        for (UUID applicationId : request.applicationIds()) {
            Application application = applicationRepository
                    .findByIdAndTenantId(applicationId, actor.tenantId())
                    .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
            if (!departmentAccess.canView(actor, application)) {
                throw new ApplicationNotFoundException(applicationId);
            }
            if (!isInQueue(application)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Application " + application.getTitle()
                                + " is not waiting for review");
            }
            applications.add(application);
        }

        Instant now = clock.instant();
        List<UUID> assigned = new ArrayList<>();
        for (Application application : applications) {
            application.setAssignedOfficerId(officer.getId());
            application.setAssignedAt(now);
            applicationRepository.save(application);

            Map<String, Object> details = new LinkedHashMap<>();
            details.put("officerId", officer.getId().toString());
            details.put("officerName", officer.getFullName());
            if (application.getDepartment() != null) {
                details.put("department", application.getDepartment());
            }
            auditService.record(application.getTenantId(), actor.userId(),
                    "APPLICATION_ASSIGNED", "application", application.getId(), details);
            assigned.add(application.getId());
        }

        return new BulkAssignResponse(assigned.size(), officer.getId(),
                officer.getFullName(), assigned);
    }

    // ---------------------------------------------------------------- helpers

    @Transactional(readOnly = true)
    public List<ReasonTemplateResponse> reasons() {
        return REASONS;
    }

    private OfficerQueueItemResponse queueItem(Application application,
            Map<UUID, String> names, Instant now) {
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState state = graph.requireState(application.getCurrentStateId());

        Business business = application.getBusinessId() == null
                ? null
                : businessRepository
                        .findByIdAndTenantId(application.getBusinessId(), application.getTenantId())
                        .orElse(null);

        String checklistItemTitle = null;
        if (application.getChecklistItemId() != null) {
            checklistItemTitle = checklistItemRepository
                    .findByIdAndTenantId(application.getChecklistItemId(),
                            application.getTenantId())
                    .flatMap(item -> ruleRepository.findById(item.getRuleId()))
                    .map(Rule::getTitle)
                    .orElse(null);
        }

        boolean overdue = application.getSlaDueAt() != null
                && application.getSlaDueAt().isBefore(now);
        Long minutesRemaining = application.getSlaDueAt() == null
                ? null
                : Duration.between(now, application.getSlaDueAt()).toMinutes();

        int documentCount = applicationDocumentRepository
                .findByTenantIdAndApplicationIdOrderByCreatedAtAsc(
                        application.getTenantId(), application.getId())
                .size();

        return new OfficerQueueItemResponse(
                application.getId(),
                application.getTitle(),
                business == null ? null : business.getName(),
                application.getDepartment(),
                Department.labelFor(application.getDepartment()),
                checklistItemTitle,
                state.getCode(),
                state.getName(),
                application.getStateEnteredAt(),
                application.getSlaDueAt(),
                overdue,
                minutesRemaining,
                application.getAssignedOfficerId(),
                application.getAssignedOfficerId() == null
                        ? null
                        : names.get(application.getAssignedOfficerId()),
                application.getAssignedAt(),
                documentCount,
                application.getUpdatedAt());
    }

    private OfficerDocumentResponse reviewDocument(ApplicationDocument attachment,
            Document document) {
        String previewUrl = null;
        Instant previewExpiresAt = null;
        try {
            DocumentStorage.SignedUrl signed = documentStorage.presignGet(
                    document.getStorageKey(), document.getFilename(),
                    document.getMime(), true);
            previewUrl = signed.url();
            previewExpiresAt = signed.expiresAt();
        } catch (RuntimeException ex) {
            log.warn("Could not create a preview URL for document {}: {}",
                    document.getId(), ex.getMessage());
        }

        return new OfficerDocumentResponse(
                attachment.getId(),
                document.getId(),
                document.getType(),
                document.getFilename(),
                document.getMime(),
                document.getVerificationStatus(),
                document.getVersion(),
                document.getExpiryDate(),
                attachment.isAutoAttached(),
                previewUrl,
                previewExpiresAt,
                document.getExtractedFields(),
                document.getCorrectedFields(),
                document.getConfidence(),
                document.getVerificationReasons(),
                document.getReviewComment());
    }

    private List<String> availableActions(AuthenticatedUser actor, Application application) {
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState current = graph.requireState(application.getCurrentStateId());
        Set<String> granted = actor.roles() == null
                ? Set.of()
                : actor.roles().stream()
                        .map(role -> role.toUpperCase(Locale.ROOT))
                        .collect(Collectors.toSet());

        List<String> actions = new ArrayList<>();
        for (WorkflowTransition transition : graph.transitions()) {
            if (!transition.getFromStateId().equals(current.getId())) {
                continue;
            }
            if (!ACTION_ORDER.contains(transition.getCode())) {
                continue;
            }
            List<String> allowed = transition.getAllowedRoles();
            boolean permitted = allowed == null || allowed.isEmpty()
                    || allowed.stream()
                            .map(role -> role.toUpperCase(Locale.ROOT))
                            .anyMatch(granted::contains);
            if (permitted) {
                actions.add(transition.getCode());
            }
        }
        actions.sort(Comparator.comparingInt(ACTION_ORDER::indexOf));
        return actions;
    }

    private List<String> parseDocuments(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, STRING_LIST);
            return parsed == null ? List.of() : parsed.stream()
                    .filter(value -> value != null && !value.isBlank())
                    .toList();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private Map<UUID, String> userNames(UUID tenantId) {
        Map<UUID, String> names = new HashMap<>();
        for (AppUser user : appUserRepository.findByTenantId(tenantId)) {
            names.put(user.getId(), user.getFullName());
        }
        return names;
    }

    private AppUser requireStaff(AuthenticatedUser actor) {
        return appUserRepository.findByIdAndTenantId(actor.userId(), actor.tenantId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Unknown user"));
    }

    private Application requireViewable(AuthenticatedUser actor, UUID applicationId) {
        Application application = applicationRepository
                .findByIdAndTenantId(applicationId, actor.tenantId())
                .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        if (!departmentAccess.canView(actor, application)) {
            throw new ApplicationNotFoundException(applicationId);
        }
        return application;
    }

    private Application requireActionable(AuthenticatedUser actor, UUID applicationId) {
        Application application = applicationRepository
                .findByIdAndTenantId(applicationId, actor.tenantId())
                .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        if (!departmentAccess.canAct(actor, application)) {
            throw new ApplicationNotFoundException(applicationId);
        }
        return application;
    }

    private boolean isInQueue(Application application) {
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState state = graph.requireState(application.getCurrentStateId());
        return QUEUE_STATES.contains(state.getCode());
    }

    private String composeReason(String reasonCode, String note) {
        String code = reasonCode == null ? "" : reasonCode.trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            return note;
        }
        ReasonTemplateResponse template = REASONS.stream()
                .filter(reason -> reason.code().equals(code))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Unknown reason code"));
        if (template.text() == null || template.text().isBlank()) {
            return note;
        }
        return note == null
                ? template.label() + ": " + template.text()
                : template.label() + ": " + template.text() + "\n\n" + note;
    }

    private static void requireReason(String composed, String message) {
        if (composed == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isAdmin(AuthenticatedUser actor) {
        return hasRole(actor, "ADMIN");
    }

    private static boolean isOfficer(AuthenticatedUser actor) {
        return hasRole(actor, "OFFICER") && !hasRole(actor, "DEPT_HEAD")
                && !hasRole(actor, "ADMIN");
    }

    private static boolean hasRole(AuthenticatedUser actor, String role) {
        return actor.roles() != null && actor.roles().stream()
                .filter(value -> value != null)
                .map(value -> value.trim().toUpperCase(Locale.ROOT))
                .anyMatch(role::equals);
    }
}
