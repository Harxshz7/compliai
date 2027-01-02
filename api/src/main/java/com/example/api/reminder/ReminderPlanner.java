package com.example.api.reminder;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.business.Business;
import com.example.api.business.BusinessRepository;
import com.example.api.checklist.Checklist;
import com.example.api.checklist.ChecklistItem;
import com.example.api.checklist.ChecklistItemRepository;
import com.example.api.checklist.ChecklistItemStatus;
import com.example.api.checklist.ChecklistRepository;
import com.example.api.document.Document;
import com.example.api.document.DocumentRepository;
import com.example.api.document.DocumentStatus;
import com.example.api.rule.Rule;
import com.example.api.rule.RuleRepository;

/**
 * Plans reminders for rule due dates and document renewals.
 * <p>
 * Dates are evaluated in Asia/Kolkata. A source with due date D gets a
 * reminder on D-30, D-15, D-7 and D-1, but only while the reminder date is
 * today or later. Re-running the planner for the same day creates no
 * duplicates: existing rows are keyed by tenant, source, due date and lead
 * time, and the database repeats that key as a unique constraint.
 */
@Service
public class ReminderPlanner {

    /** All reminders are planned on the business day in India. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    /** Lead times, in days before the due date. */
    public static final List<Integer> LEAD_TIMES = List.of(30, 15, 7, 1);

    private static final Set<String> CLOSED_ITEM_STATUSES = Set.of(
            ChecklistItemStatus.APPROVED,
            ChecklistItemStatus.COMPLETED,
            ChecklistItemStatus.WAIVED);

    private final BusinessRepository businessRepository;
    private final ChecklistRepository checklistRepository;
    private final ChecklistItemRepository checklistItemRepository;
    private final DocumentRepository documentRepository;
    private final RuleRepository ruleRepository;
    private final ReminderRepository reminderRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public ReminderPlanner(BusinessRepository businessRepository,
            ChecklistRepository checklistRepository,
            ChecklistItemRepository checklistItemRepository,
            DocumentRepository documentRepository,
            RuleRepository ruleRepository,
            ReminderRepository reminderRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.businessRepository = businessRepository;
        this.checklistRepository = checklistRepository;
        this.checklistItemRepository = checklistItemRepository;
        this.documentRepository = documentRepository;
        this.ruleRepository = ruleRepository;
        this.reminderRepository = reminderRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /** Today's date in Asia/Kolkata. */
    public LocalDate today() {
        return LocalDate.now(clock.withZone(ZONE));
    }

    /**
     * Runs the planner for every tenant. The scheduled job calls this; it runs
     * without a request, so no tenant filter is active and every row is seen.
     */
    @Transactional
    public List<ReminderRunResponse> runForAllTenants() {
        LocalDate today = today();
        Set<UUID> tenantIds = new HashSet<>();
        businessRepository.findAll().forEach(business -> tenantIds.add(business.getTenantId()));
        documentRepository.findAll().forEach(document -> tenantIds.add(document.getTenantId()));

        List<ReminderRunResponse> results = new ArrayList<>();
        for (UUID tenantId : tenantIds) {
            results.add(planForTenant(tenantId, today));
        }
        return results;
    }

    /** Runs the planner for one tenant as of today in Asia/Kolkata. */
    @Transactional
    public ReminderRunResponse runForTenant(UUID tenantId) {
        return planForTenant(tenantId, today());
    }

    /** Runs the planner for one tenant and an explicit date; used by tests. */
    @Transactional
    public ReminderRunResponse planForTenant(UUID tenantId, LocalDate today) {
        List<Business> businesses = businessRepository.findByTenantId(tenantId);

        Map<UUID, Rule> rules = ruleRepository.findAll().stream()
                .collect(Collectors.toMap(Rule::getId, Function.identity(), (a, b) -> a));

        // Current due date for each source that still needs reminders.
        Map<ReminderKey, LocalDate> eligible = new LinkedHashMap<>();
        Map<UUID, UUID> sourceBusiness = new HashMap<>();
        Map<UUID, String> titles = new HashMap<>();

        int sources = 0;
        for (Business business : businesses) {
            Checklist checklist = checklistRepository
                    .findByBusinessIdAndTenantId(business.getId(), tenantId)
                    .orElse(null);
            if (checklist == null) {
                continue;
            }
            for (ChecklistItem item : checklistItemRepository.findByChecklistId(checklist.getId())) {
                sourceBusiness.put(item.getId(), business.getId());
                if (CLOSED_ITEM_STATUSES.contains(item.getStatus())) {
                    continue;
                }
                Rule rule = rules.get(item.getRuleId());

                LocalDate due = item.getDueDate();
                if (due == null && rule != null) {
                    // Rule validity: the due date runs from the day the item
                    // was created, plus the rule's due window.
                    due = item.getCreatedAt() == null
                            ? today
                            : LocalDate.ofInstant(item.getCreatedAt(), ZONE).plusDays(rule.getDueDays());
                    item.setDueDate(due);
                    checklistItemRepository.save(item);
                }
                if (due == null) {
                    continue;
                }

                String title = rule == null ? "Compliance item" : rule.getTitle();
                ReminderKey key = new ReminderKey(ReminderSourceType.RULE_DUE, item.getId());
                eligible.put(key, due);
                titles.put(item.getId(), title);
                sources++;
            }
        }

        for (Document document : documentRepository
                .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, DocumentStatus.ACTIVE)) {
            if (document.getExpiryDate() == null) {
                continue;
            }
            ReminderKey key = new ReminderKey(ReminderSourceType.DOCUMENT_EXPIRY, document.getId());
            eligible.put(key, document.getExpiryDate());
            titles.put(document.getId(), "Renew " + document.getType());
            if (document.getChecklistItemId() != null) {
                sourceBusiness.put(document.getId(), sourceBusiness.get(document.getChecklistItemId()));
            }
            sources++;
        }

        List<Reminder> existing = reminderRepository
                .findByTenantIdOrderByRemindOnAscDueDateAsc(tenantId);
        Set<ReminderKey> existingKeys = new HashSet<>();
        int removed = 0;
        for (Reminder reminder : existing) {
            ReminderKey key = new ReminderKey(reminder.getSourceType(), reminder.getSourceId());
            boolean stale = !eligible.containsKey(key)
                    || !eligible.get(key).equals(reminder.getDueDate());
            if (stale) {
                reminderRepository.delete(reminder);
                removed++;
            } else {
                existingKeys.add(new ReminderKey(
                        reminder.getSourceType(), reminder.getSourceId(), reminder.getDaysBefore()));
            }
        }

        int created = 0;
        for (Map.Entry<ReminderKey, LocalDate> entry : eligible.entrySet()) {
            ReminderKey key = entry.getKey();
            LocalDate due = entry.getValue();
            UUID businessId = sourceBusiness.get(key.sourceId());
            for (Integer daysBefore : LEAD_TIMES) {
                LocalDate remindOn = due.minusDays(daysBefore);
                if (remindOn.isBefore(today)) {
                    continue;
                }
                if (existingKeys.contains(new ReminderKey(key.sourceType(), key.sourceId(), daysBefore))) {
                    continue;
                }
                Reminder reminder = new Reminder();
                reminder.setTenantId(tenantId);
                reminder.setSourceType(key.sourceType());
                reminder.setSourceId(key.sourceId());
                reminder.setBusinessId(businessId);
                reminder.setTitle(titles.get(key.sourceId()));
                reminder.setDueDate(due);
                reminder.setRemindOn(remindOn);
                reminder.setDaysBefore(daysBefore);
                reminderRepository.save(reminder);
                created++;
            }
        }

        List<RemindersDueEvent.DueReminder> dueToday = reminderRepository
                .findByTenantIdAndRemindOnBetweenOrderByRemindOnAscDueDateAsc(tenantId, today, today)
                .stream()
                .map(reminder -> new RemindersDueEvent.DueReminder(
                        reminder.getId(),
                        reminder.getTitle(),
                        reminder.getDueDate(),
                        reminder.getDaysBefore(),
                        reminder.getSourceType(),
                        reminder.getBusinessId()))
                .toList();
        eventPublisher.publishEvent(new RemindersDueEvent(tenantId, today, dueToday));

        return new ReminderRunResponse(tenantId, today, sources, created, removed);
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> list(UUID tenantId, LocalDate from, LocalDate to) {
        LocalDate today = today();
        return reminderRepository
                .findByTenantIdAndRemindOnBetweenOrderByRemindOnAscDueDateAsc(tenantId, from, to)
                .stream()
                .map(reminder -> new ReminderResponse(
                        reminder.getId(),
                        reminder.getSourceType(),
                        reminder.getSourceId(),
                        reminder.getBusinessId(),
                        reminder.getTitle(),
                        reminder.getDueDate(),
                        reminder.getRemindOn(),
                        reminder.getDaysBefore(),
                        statusFor(reminder.getDueDate(), today)))
                .toList();
    }

    /**
     * Due dates and renewals for the calendar. Unlike reminders, this includes
     * overdue and completed items so the view shows the full picture.
     */
    @Transactional(readOnly = true)
    public List<CalendarEventResponse> events(UUID tenantId, LocalDate from, LocalDate to) {
        LocalDate today = today();
        List<Business> businesses = businessRepository.findByTenantId(tenantId);
        Map<UUID, String> businessNames = businesses.stream()
                .collect(Collectors.toMap(Business::getId, Business::getName, (a, b) -> a));

        Map<UUID, Rule> rules = ruleRepository.findAll().stream()
                .collect(Collectors.toMap(Rule::getId, Function.identity(), (a, b) -> a));

        List<CalendarEventResponse> events = new ArrayList<>();
        Map<UUID, UUID> itemBusiness = new HashMap<>();

        for (Business business : businesses) {
            Checklist checklist = checklistRepository
                    .findByBusinessIdAndTenantId(business.getId(), tenantId)
                    .orElse(null);
            if (checklist == null) {
                continue;
            }
            for (ChecklistItem item : checklistItemRepository.findByChecklistId(checklist.getId())) {
                itemBusiness.put(item.getId(), business.getId());
                if (item.getDueDate() == null) {
                    continue;
                }
                Rule rule = rules.get(item.getRuleId());
                boolean done = CLOSED_ITEM_STATUSES.contains(item.getStatus());
                String status = done
                        ? "COMPLETED"
                        : statusFor(item.getDueDate(), today);
                if (inRange(item.getDueDate(), from, to)) {
                    events.add(new CalendarEventResponse(
                            ReminderSourceType.RULE_DUE + ":" + item.getId(),
                            ReminderSourceType.RULE_DUE,
                            item.getId(),
                            business.getId(),
                            business.getName(),
                            rule == null ? "Compliance item" : rule.getTitle(),
                            item.getDueDate(),
                            status,
                            ChronoUnit.DAYS.between(today, item.getDueDate())));
                }
            }
        }

        for (Document document : documentRepository
                .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, DocumentStatus.ACTIVE)) {
            if (document.getExpiryDate() == null || !inRange(document.getExpiryDate(), from, to)) {
                continue;
            }
            UUID businessId = document.getChecklistItemId() == null
                    ? null
                    : itemBusiness.get(document.getChecklistItemId());
            events.add(new CalendarEventResponse(
                    ReminderSourceType.DOCUMENT_EXPIRY + ":" + document.getId(),
                    ReminderSourceType.DOCUMENT_EXPIRY,
                    document.getId(),
                    businessId,
                    businessId == null ? null : businessNames.get(businessId),
                    "Renew " + document.getType(),
                    document.getExpiryDate(),
                    statusFor(document.getExpiryDate(), today),
                    ChronoUnit.DAYS.between(today, document.getExpiryDate())));
        }

        events.sort(Comparator
                .comparing(CalendarEventResponse::date)
                .thenComparing(CalendarEventResponse::title));
        return events;
    }

    /** OVERDUE, DUE_TODAY, DUE_SOON (7 days) or UPCOMING. */
    static String statusFor(LocalDate dueDate, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, dueDate);
        if (days < 0) {
            return "OVERDUE";
        }
        if (days == 0) {
            return "DUE_TODAY";
        }
        if (days <= 7) {
            return "DUE_SOON";
        }
        return "UPCOMING";
    }

    private static boolean inRange(LocalDate date, LocalDate from, LocalDate to) {
        return !date.isBefore(from) && !date.isAfter(to);
    }

    private record ReminderKey(String sourceType, UUID sourceId, Integer daysBefore) {

        ReminderKey(String sourceType, UUID sourceId) {
            this(sourceType, sourceId, null);
        }
    }
}
