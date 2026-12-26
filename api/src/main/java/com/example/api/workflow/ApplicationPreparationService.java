package com.example.api.workflow;

import java.time.Clock;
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

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.audit.AuditLog;
import com.example.api.audit.AuditLogRepository;
import com.example.api.audit.AuditService;
import com.example.api.business.Business;
import com.example.api.business.BusinessNotFoundException;
import com.example.api.business.BusinessRepository;
import com.example.api.checklist.Checklist;
import com.example.api.checklist.ChecklistItem;
import com.example.api.checklist.ChecklistItemNotFoundException;
import com.example.api.checklist.ChecklistItemRepository;
import com.example.api.checklist.ChecklistNotFoundException;
import com.example.api.checklist.ChecklistRepository;
import com.example.api.department.Department;
import com.example.api.department.DepartmentAccess;
import com.example.api.document.Document;
import com.example.api.document.DocumentRepository;
import com.example.api.document.DocumentStatus;
import com.example.api.document.DocumentVerificationStatus;
import com.example.api.rule.Rule;
import com.example.api.rule.RuleRepository;
import com.example.api.security.AuthenticatedUser;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Application preparation and tracking.
 * <ul>
 *   <li>Creates a draft application from one checklist item of a business.</li>
 *   <li>Auto-attaches active verified or approved documents of that item.</li>
 *   <li>Builds a pre-submit validation report that mirrors the submit guards.</li>
 *   <li>Submits the draft, or resubmits it after a query is raised.</li>
 *   <li>Serves the tracker timeline with state changes, comments and query responses.</li>
 * </ul>
 */
@Service
public class ApplicationPreparationService {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};
    private static final String STATE_CHANGE = "STATE_CHANGE";
    private static final String AUDIT_ENTITY = "application";

    private final WorkflowEngine workflowEngine;
    private final WorkflowConfigService configService;
    private final WorkflowGuardRegistry guardRegistry;
    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationMessageRepository applicationMessageRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final BusinessRepository businessRepository;
    private final ChecklistRepository checklistRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final RuleRepository ruleRepository;
    private final DocumentRepository documentRepository;
    private final AppUserRepository appUserRepository;
    private final DepartmentAccess departmentAccess;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ApplicationPreparationService(WorkflowEngine workflowEngine,
            WorkflowConfigService configService,
            WorkflowGuardRegistry guardRegistry,
            ApplicationRepository applicationRepository,
            ApplicationDocumentRepository applicationDocumentRepository,
            ApplicationMessageRepository applicationMessageRepository,
            AuditLogRepository auditLogRepository,
            AuditService auditService,
            BusinessRepository businessRepository,
            ChecklistRepository checklistRepository,
            ChecklistItemRepository checklistItemRepository,
            RuleRepository ruleRepository,
            DocumentRepository documentRepository,
            AppUserRepository appUserRepository,
            DepartmentAccess departmentAccess,
            ObjectMapper objectMapper,
            Clock clock) {
        this.workflowEngine = workflowEngine;
        this.configService = configService;
        this.guardRegistry = guardRegistry;
        this.applicationRepository = applicationRepository;
        this.applicationDocumentRepository = applicationDocumentRepository;
        this.applicationMessageRepository = applicationMessageRepository;
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
        this.businessRepository = businessRepository;
        this.checklistRepository = checklistRepository;
        this.checklistItemRepository = checklistItemRepository;
        this.ruleRepository = ruleRepository;
        this.documentRepository = documentRepository;
        this.appUserRepository = appUserRepository;
        this.departmentAccess = departmentAccess;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    // --------------------------------------------------------------- preparation

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public ApplicationDetailResponse createFromChecklistItem(
            AuthenticatedUser actor, CreateFromChecklistItemRequest request) {
        UUID itemId = request == null ? null : request.checklistItemId();
        if (itemId == null) {
            throw new WorkflowValidationException("checklistItemId", "Choose a checklist item");
        }
        UUID tenantId = actor.tenantId();
        ChecklistItem item = checklistItemRepository.findByIdAndTenantId(itemId, tenantId)
                .orElseThrow(() -> new ChecklistItemNotFoundException(itemId));
        Checklist checklist = checklistRepository.findByIdAndTenantId(item.getChecklistId(), tenantId)
                .orElseThrow(() -> new ChecklistNotFoundException(itemId));
        Business business = businessRepository.findByIdAndTenantId(checklist.getBusinessId(), tenantId)
                .orElseThrow(() -> new BusinessNotFoundException(checklist.getBusinessId()));
        Rule rule = ruleRepository.findById(item.getRuleId()).orElse(null);

        String requestedTitle = request.title() == null ? "" : request.title().trim();
        String title = !requestedTitle.isEmpty()
                ? requestedTitle
                : rule != null && rule.getTitle() != null ? rule.getTitle() : "Compliance application";

        ApplicationResponse created = workflowEngine.create(actor,
                new CreateApplicationRequest(title, business.getId(), null));
        Application application = applicationRepository.findByIdAndTenantId(created.id(), tenantId)
                .orElseThrow(() -> new ApplicationNotFoundException(created.id()));
        application.setChecklistItemId(item.getId());
        if (rule != null) {
            Optional<Department> department = Department.forRuleCode(rule.getCode());
            if (department.isPresent()) {
                application.setDepartment(department.get().code());
            }
        }
        application = applicationRepository.saveAndFlush(application);

        int attachedCount = attachVerifiedDocuments(application, item);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("checklistItemId", item.getId().toString());
        details.put("businessId", business.getId().toString());
        details.put("attachedDocuments", attachedCount);
        auditService.record(tenantId, actor.userId(), "APPLICATION_PREPARED",
                AUDIT_ENTITY, application.getId(), details);

        return buildDetail(actor, application);
    }

    @Transactional(readOnly = true)
    public ApplicationDetailResponse getDetail(AuthenticatedUser actor, UUID applicationId) {
        Application application = requireVisible(actor, applicationId);
        return buildDetail(actor, application);
    }

    // ---------------------------------------------------------------- validation

    @Transactional(readOnly = true)
    public ValidationReportResponse validationReport(AuthenticatedUser actor, UUID applicationId) {
        Application application = requireVisible(actor, applicationId);
        UUID tenantId = application.getTenantId();
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState current = graph.requireState(application.getCurrentStateId());
        String stateCode = current.getCode();

        List<ValidationReportResponse.ValidationCheck> checks = new ArrayList<>();

        checks.add(new ValidationReportResponse.ValidationCheck(
                "CHECKLIST_ITEM",
                "Linked to a checklist item",
                application.getChecklistItemId() != null,
                application.getChecklistItemId() != null
                        ? "Application is linked to a checklist item"
                        : "Application is not linked to a checklist item"));

        checks.add(new ValidationReportResponse.ValidationCheck(
                "BUSINESS",
                "Linked to a business",
                application.getBusinessId() != null,
                application.getBusinessId() != null
                        ? "Application is linked to a business"
                        : "Application is not linked to a business"));

        List<ValidationReportResponse.RequirementStatus> requirements = new ArrayList<>();
        Checklist checklist = application.getBusinessId() == null
                ? null
                : checklistRepository
                        .findByBusinessIdAndTenantId(application.getBusinessId(), tenantId)
                        .orElse(null);

        if (checklist == null) {
            checks.add(new ValidationReportResponse.ValidationCheck(
                    "CHECKLIST", "Business checklist exists", false,
                    "Business has no compliance checklist"));
        } else {
            Map<UUID, Rule> rules = loadRules(
                    checklistItemRepository.findByChecklistId(checklist.getId()));
            for (ChecklistItem item : checklistItemRepository.findByChecklistId(checklist.getId())) {
                List<String> required = parseDocuments(item.getRequiredDocuments());
                if (required.isEmpty()) {
                    continue;
                }
                List<ValidationReportResponse.DocumentSummary> verified = verifiedDocumentSummaries(
                        tenantId, item.getId());
                Rule rule = rules.get(item.getRuleId());
                requirements.add(new ValidationReportResponse.RequirementStatus(
                        item.getId(),
                        rule == null ? null : rule.getTitle(),
                        rule == null ? null : rule.getCode(),
                        required,
                        !verified.isEmpty(),
                        verified));
            }
            long missing = requirements.stream().filter(requirement -> !requirement.satisfied()).count();
            checks.add(new ValidationReportResponse.ValidationCheck(
                    "REQUIRED_DOCUMENTS",
                    "Required documents are verified",
                    missing == 0,
                    missing == 0
                            ? requirements.isEmpty()
                                    ? "No checklist items require documents"
                                    : "Every checklist item with required documents has a verified document"
                            : missing + " checklist item(s) are missing a verified document"));
        }

        boolean submittableState = "DRAFT".equals(stateCode) || "QUERY_RAISED".equals(stateCode);
        checks.add(new ValidationReportResponse.ValidationCheck(
                "SUBMITTABLE_STATE",
                "Application is in a submittable state",
                submittableState,
                submittableState
                        ? "Application can be submitted from " + stateCode
                        : "Application is " + stateCode + " and cannot be submitted now"));

        String targetState = "DRAFT".equals(stateCode)
                ? "SUBMITTED"
                : "QUERY_RAISED".equals(stateCode) ? "RESUBMITTED" : null;
        if (targetState != null) {
            Optional<WorkflowTransition> transitionOpt = graph.findTransition(stateCode, targetState);
            if (transitionOpt.isEmpty()) {
                checks.add(new ValidationReportResponse.ValidationCheck(
                        "SUBMIT_TRANSITION",
                        "Submit transition is configured",
                        false,
                        "No transition from " + stateCode + " to " + targetState));
            } else {
                WorkflowTransition transition = transitionOpt.get();
                checks.add(new ValidationReportResponse.ValidationCheck(
                        "SUBMIT_TRANSITION",
                        "Submit transition is configured",
                        true,
                        "Transition " + transition.getCode() + " is available"));
                WorkflowGuardContext context = new WorkflowGuardContext(
                        tenantId, application, actor.userId(),
                        actor.roles() == null ? Set.of() : Set.copyOf(actor.roles()));
                for (String guardCode : transition.getGuards()) {
                    GuardResult result = guardRegistry.evaluate(guardCode, context);
                    String reason = result.reason() == null || result.reason().isBlank()
                            ? "Guard failed"
                            : result.reason();
                    checks.add(new ValidationReportResponse.ValidationCheck(
                            guardCode,
                            "Guard " + guardCode,
                            result.allowed(),
                            result.allowed() ? "Guard passed" : reason));
                }
            }
        }

        boolean ready = checks.stream().allMatch(ValidationReportResponse.ValidationCheck::passed);
        return new ValidationReportResponse(
                application.getId(),
                stateCode,
                ready,
                ready,
                clock.instant(),
                checks,
                requirements);
    }

    // --------------------------------------------------------------------- submit

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public ApplicationResponse submit(AuthenticatedUser actor, UUID applicationId, String comment) {
        Application application = requireVisible(actor, applicationId);
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState current = graph.requireState(application.getCurrentStateId());
        String stateCode = current.getCode();
        String targetState;
        if ("DRAFT".equals(stateCode)) {
            targetState = "SUBMITTED";
        } else if ("QUERY_RAISED".equals(stateCode)) {
            targetState = "RESUBMITTED";
        } else {
            throw new IllegalWorkflowTransitionException(
                    "Application cannot be submitted from " + stateCode);
        }

        if (application.getChecklistItemId() != null) {
            checklistItemRepository
                    .findByIdAndTenantId(application.getChecklistItemId(), application.getTenantId())
                    .ifPresent(item -> attachVerifiedDocuments(application, item));
        }
        return workflowEngine.transition(actor, applicationId, targetState, comment);
    }

    // ----------------------------------------------------------- messages/tracker

    @Transactional
    public ApplicationMessageResponse addComment(AuthenticatedUser actor, UUID applicationId,
            String body) {
        Application application = requireVisible(actor, applicationId);
        return saveMessage(actor, application, ApplicationMessage.KIND_COMMENT, body,
                "APPLICATION_COMMENT_ADDED");
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public ApplicationMessageResponse respondToQuery(AuthenticatedUser actor, UUID applicationId,
            String body) {
        Application application = requireVisible(actor, applicationId);
        WorkflowGraph graph = configService.loadById(application.getWorkflowDefinitionId());
        WorkflowState current = graph.requireState(application.getCurrentStateId());
        if (!"QUERY_RAISED".equals(current.getCode())) {
            throw new WorkflowValidationException("state",
                    "A query response can only be added while a query is raised");
        }
        return saveMessage(actor, application, ApplicationMessage.KIND_QUERY_RESPONSE, body,
                "APPLICATION_QUERY_RESPONDED");
    }

    @Transactional(readOnly = true)
    public List<TimelineEntryResponse> timeline(AuthenticatedUser actor, UUID applicationId) {
        Application application = requireVisible(actor, applicationId);
        UUID tenantId = application.getTenantId();
        Map<UUID, String> names = new HashMap<>();

        List<TimelineEntryResponse> entries = new ArrayList<>();
        for (AuditLog log : auditLogRepository
                .findByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtAsc(
                        tenantId, AUDIT_ENTITY, applicationId)) {
            if (!"APPLICATION_CREATED".equals(log.getAction())
                    && !"WORKFLOW_TRANSITION".equals(log.getAction())) {
                continue;
            }
            JsonNode details = parseJson(log.getDetails());
            boolean created = "APPLICATION_CREATED".equals(log.getAction());
            String fromState = created ? null : text(details, "fromState");
            String toState = created ? text(details, "state") : text(details, "toState");
            String transition = created ? "CREATE" : text(details, "transition");
            String eventType = created ? "APPLICATION_CREATED" : text(details, "eventType");
            entries.add(new TimelineEntryResponse(
                    log.getId(),
                    STATE_CHANGE,
                    log.getCreatedAt(),
                    log.getActorUserId(),
                    null,
                    fromState,
                    toState,
                    transition,
                    eventType,
                    created ? null : text(details, "comment")));
        }

        for (ApplicationMessage message : applicationMessageRepository
                .findByTenantIdAndApplicationIdOrderByCreatedAtAsc(tenantId, applicationId)) {
            entries.add(new TimelineEntryResponse(
                    message.getId(),
                    message.getKind(),
                    message.getCreatedAt(),
                    message.getAuthorUserId(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    message.getBody()));
        }

        for (TimelineEntryResponse entry : entries) {
            if (entry.actorUserId() != null) {
                names.computeIfAbsent(entry.actorUserId(), id -> userName(tenantId, id));
            }
        }

        List<TimelineEntryResponse> named = new ArrayList<>();
        for (TimelineEntryResponse entry : entries) {
            named.add(new TimelineEntryResponse(
                    entry.id(),
                    entry.type(),
                    entry.at(),
                    entry.actorUserId(),
                    entry.actorUserId() == null ? null : names.get(entry.actorUserId()),
                    entry.fromState(),
                    entry.toState(),
                    entry.transition(),
                    entry.eventType(),
                    entry.body()));
        }
        named.sort(Comparator
                .comparing(TimelineEntryResponse::at,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(entry -> STATE_CHANGE.equals(entry.type()) ? 0 : 1)
                .thenComparing(entry -> entry.id() == null ? "" : entry.id().toString()));
        return named;
    }

    // -------------------------------------------------------------------- helpers

    private ApplicationMessageResponse saveMessage(AuthenticatedUser actor, Application application,
            String kind, String rawBody, String auditAction) {
        String body = rawBody == null ? "" : rawBody.trim();
        if (body.isEmpty()) {
            throw new WorkflowValidationException("body", "Write a message first");
        }
        if (body.length() > 2000) {
            throw new WorkflowValidationException("body",
                    "Message must be 2000 characters or fewer");
        }
        ApplicationMessage message = new ApplicationMessage();
        message.setTenantId(application.getTenantId());
        message.setApplicationId(application.getId());
        message.setAuthorUserId(actor.userId());
        message.setKind(kind);
        message.setBody(body);
        ApplicationMessage saved = applicationMessageRepository.saveAndFlush(message);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("messageId", saved.getId().toString());
        details.put("kind", kind);
        auditService.record(application.getTenantId(), actor.userId(), auditAction,
                AUDIT_ENTITY, application.getId(), details);

        return new ApplicationMessageResponse(
                saved.getId(),
                saved.getKind(),
                saved.getBody(),
                saved.getAuthorUserId(),
                userName(application.getTenantId(), actor.userId()),
                saved.getCreatedAt());
    }

    private ApplicationDetailResponse buildDetail(AuthenticatedUser actor, Application application) {
        UUID tenantId = application.getTenantId();
        ApplicationResponse view = workflowEngine.get(actor, application.getId());
        String businessName = application.getBusinessId() == null
                ? null
                : businessRepository.findByIdAndTenantId(application.getBusinessId(), tenantId)
                        .map(Business::getName)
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

        List<ApplicationAttachmentResponse> attachments = new ArrayList<>();
        for (ApplicationDocument attachment : applicationDocumentRepository
                .findByTenantIdAndApplicationIdOrderByCreatedAtAsc(tenantId, application.getId())) {
            documentRepository.findByIdAndTenantId(attachment.getDocumentId(), tenantId)
                    .ifPresent(document -> attachments.add(
                            ApplicationAttachmentResponse.from(attachment, document)));
        }

        return new ApplicationDetailResponse(
                view,
                businessName,
                checklistItemTitle,
                checklistItemRuleCode,
                requiredDocuments,
                attachments);
    }

    private int attachVerifiedDocuments(Application application, ChecklistItem item) {
        UUID tenantId = application.getTenantId();
        List<Document> documents = documentRepository
                .findByTenantIdAndChecklistItemIdAndStatusOrderByCreatedAtDesc(
                        tenantId, item.getId(), DocumentStatus.ACTIVE);
        int attached = 0;
        for (Document document : documents) {
            if (!isVerified(document)) {
                continue;
            }
            if (applicationDocumentRepository
                    .findByTenantIdAndApplicationIdAndDocumentId(
                            tenantId, application.getId(), document.getId())
                    .isPresent()) {
                continue;
            }
            ApplicationDocument attachment = new ApplicationDocument();
            attachment.setTenantId(tenantId);
            attachment.setApplicationId(application.getId());
            attachment.setDocumentId(document.getId());
            attachment.setAutoAttached(true);
            applicationDocumentRepository.saveAndFlush(attachment);
            attached++;
        }
        return attached;
    }

    private List<ValidationReportResponse.DocumentSummary> verifiedDocumentSummaries(
            UUID tenantId, UUID checklistItemId) {
        List<ValidationReportResponse.DocumentSummary> summaries = new ArrayList<>();
        for (Document document : documentRepository
                .findByTenantIdAndChecklistItemIdAndStatusOrderByCreatedAtDesc(
                        tenantId, checklistItemId, DocumentStatus.ACTIVE)) {
            if (isVerified(document)) {
                summaries.add(new ValidationReportResponse.DocumentSummary(
                        document.getId(),
                        document.getFilename(),
                        document.getType(),
                        document.getVerificationStatus()));
            }
        }
        return summaries;
    }

    private static boolean isVerified(Document document) {
        String status = document.getVerificationStatus();
        return DocumentVerificationStatus.VERIFIED.equals(status)
                || DocumentVerificationStatus.APPROVED.equals(status);
    }

    private Application requireVisible(AuthenticatedUser actor, UUID applicationId) {
        Application application = applicationRepository
                .findByIdAndTenantId(applicationId, actor.tenantId())
                .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        if (!departmentAccess.canView(actor, application)) {
            throw new ApplicationNotFoundException(applicationId);
        }
        return application;
    }

    private String userName(UUID tenantId, UUID userId) {
        if (userId == null) {
            return null;
        }
        return appUserRepository.findByIdAndTenantId(userId, tenantId)
                .map(AppUser::getFullName)
                .orElse(null);
    }

    private Map<UUID, Rule> loadRules(List<ChecklistItem> items) {
        List<UUID> ruleIds = items.stream().map(ChecklistItem::getRuleId).distinct().toList();
        if (ruleIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Rule> map = new HashMap<>();
        for (Rule rule : ruleRepository.findAllById(ruleIds)) {
            map.put(rule.getId(), rule);
        }
        return map;
    }

    private JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asText();
    }

    private List<String> parseDocuments(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, STRING_LIST);
            if (parsed == null) {
                return List.of();
            }
            return parsed.stream()
                    .filter(value -> value != null && !value.isBlank())
                    .toList();
        } catch (Exception ex) {
            return List.of();
        }
    }
}
