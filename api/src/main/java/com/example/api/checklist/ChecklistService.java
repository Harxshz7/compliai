package com.example.api.checklist;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.business.Business;
import com.example.api.business.BusinessNotFoundException;
import com.example.api.business.BusinessRepository;
import com.example.api.business.BusinessStatus;
import com.example.api.rule.Rule;
import com.example.api.rule.RuleEvaluator;
import com.example.api.rule.RuleRepository;
import com.example.api.security.TenantContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Builds and maintains a business checklist.
 * <p>
 * When onboarding completes, the checklist and its items are created from the
 * rules that match the profile. When the profile changes, the checklist is
 * diffed instead of overwritten: matching items keep their status, due date
 * and documents; items for rules that no longer match are removed; items for
 * newly matching rules are added.
 */
@Service
public class ChecklistService {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};

    private final BusinessRepository businessRepository;
    private final RuleRepository ruleRepository;
    private final RuleEvaluator ruleEvaluator;
    private final ChecklistRepository checklistRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final ObjectMapper objectMapper;

    public ChecklistService(BusinessRepository businessRepository,
            RuleRepository ruleRepository,
            RuleEvaluator ruleEvaluator,
            ChecklistRepository checklistRepository,
            ChecklistItemRepository checklistItemRepository,
            ObjectMapper objectMapper) {
        this.businessRepository = businessRepository;
        this.ruleRepository = ruleRepository;
        this.ruleEvaluator = ruleEvaluator;
        this.checklistRepository = checklistRepository;
        this.checklistItemRepository = checklistItemRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Creates the checklist if needed, then adds and removes items so it
     * matches the rules that match the business profile now.
     */
    @Transactional
    public void syncFor(Business business) {
        if (!BusinessStatus.ACTIVE.equals(business.getStatus())) {
            return;
        }

        UUID tenantId = business.getTenantId();
        List<Rule> matched = ruleEvaluator.evaluate(business);
        Map<UUID, Rule> matchedByRuleId = matched.stream()
                .collect(Collectors.toMap(Rule::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        Checklist checklist = checklistRepository
                .findByBusinessIdAndTenantId(business.getId(), tenantId)
                .orElseGet(() -> {
                    Checklist created = new Checklist();
                    created.setTenantId(tenantId);
                    created.setBusinessId(business.getId());
                    return checklistRepository.save(created);
                });

        List<ChecklistItem> existingItems = checklistItemRepository.findByChecklistId(checklist.getId());
        Map<UUID, ChecklistItem> existingByRuleId = new HashMap<>();
        for (ChecklistItem item : existingItems) {
            existingByRuleId.put(item.getRuleId(), item);
        }

        // Remove items whose rule no longer matches the profile.
        for (ChecklistItem item : existingItems) {
            if (!matchedByRuleId.containsKey(item.getRuleId())) {
                checklistItemRepository.delete(item);
            }
        }

        // Add items for rules that matched for the first time.
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (Rule rule : matched) {
            if (existingByRuleId.containsKey(rule.getId())) {
                continue;
            }
            ChecklistItem item = new ChecklistItem();
            item.setTenantId(tenantId);
            item.setChecklistId(checklist.getId());
            item.setRuleId(rule.getId());
            item.setStatus(ChecklistItemStatus.PENDING);
            item.setDueDate(today.plusDays(rule.getDueDays()));
            item.setRequiredDocuments(normalizeDocuments(rule.getRequiredDocuments()));
            checklistItemRepository.save(item);
        }
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public ChecklistResponse getForBusiness(UUID businessId) {
        UUID tenantId = TenantContext.requireTenantId();
        businessRepository.findByIdAndTenantId(businessId, tenantId)
                .orElseThrow(() -> new BusinessNotFoundException(businessId));
        Checklist checklist = checklistRepository.findByBusinessIdAndTenantId(businessId, tenantId)
                .orElseThrow(() -> new ChecklistNotFoundException(businessId));

        List<ChecklistItem> items = checklistItemRepository.findByChecklistId(checklist.getId());
        Map<UUID, Rule> rules = loadRules(items);
        List<ChecklistItemResponse> responses = items.stream()
                .map(item -> toResponse(item, rules.get(item.getRuleId())))
                .sorted(Comparator
                        .comparing(ChecklistItemResponse::dueDate,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(item -> item.ruleCode() == null ? "" : item.ruleCode()))
                .toList();

        return new ChecklistResponse(checklist.getId(), checklist.getBusinessId(),
                checklist.getCreatedAt(), checklist.getUpdatedAt(), responses);
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public ChecklistItemResponse updateItem(UUID itemId, ChecklistItemUpdateRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        String newStatus = null;
        if (request.status() != null) {
            newStatus = request.status().trim().toUpperCase(java.util.Locale.ROOT);
            if (!ChecklistItemStatus.ALL.contains(newStatus)) {
                errors.put("status", "Choose a status from PENDING, IN_PROGRESS, SUBMITTED, APPROVED, COMPLETED or WAIVED");
            }
        }
        if (newStatus == null && request.dueDate() == null) {
            errors.put("status", "Provide a status or a due date");
        }
        if (!errors.isEmpty()) {
            throw new ChecklistValidationException(errors);
        }

        ChecklistItem item = checklistItemRepository.findById(itemId)
                .orElseThrow(() -> new ChecklistItemNotFoundException(itemId));

        if (newStatus != null) {
            boolean nowDone = ChecklistItemStatus.APPROVED.equals(newStatus)
                    || ChecklistItemStatus.COMPLETED.equals(newStatus);
            boolean wasDone = ChecklistItemStatus.APPROVED.equals(item.getStatus())
                    || ChecklistItemStatus.COMPLETED.equals(item.getStatus());
            if (nowDone && !wasDone) {
                item.setCompletedAt(Instant.now());
            } else if (!nowDone) {
                item.setCompletedAt(null);
            }
            item.setStatus(newStatus);
        }
        if (request.dueDate() != null) {
            item.setDueDate(request.dueDate());
        }

        ChecklistItem saved = checklistItemRepository.save(item);
        Rule rule = ruleRepository.findById(saved.getRuleId()).orElse(null);
        return toResponse(saved, rule);
    }

    private Map<UUID, Rule> loadRules(List<ChecklistItem> items) {
        List<UUID> ruleIds = items.stream().map(ChecklistItem::getRuleId).distinct().toList();
        if (ruleIds.isEmpty()) {
            return Map.of();
        }
        return ruleRepository.findAllById(ruleIds).stream()
                .collect(Collectors.toMap(Rule::getId, Function.identity()));
    }

    private ChecklistItemResponse toResponse(ChecklistItem item, Rule rule) {
        List<String> documents = parseDocuments(item.getRequiredDocuments());
        return new ChecklistItemResponse(
                item.getId(),
                item.getRuleId(),
                rule == null ? null : rule.getCode(),
                rule == null ? null : rule.getTitle(),
                rule == null ? null : rule.getDescription(),
                item.getStatus(),
                item.getDueDate(),
                documents,
                item.getCompletedAt(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

    private List<String> parseDocuments(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, STRING_LIST);
            return parsed == null ? List.of() : new ArrayList<>(parsed);
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private String normalizeDocuments(String json) {
        if (json == null || json.isBlank()) {
            return "[]";
        }
        return json;
    }
}
