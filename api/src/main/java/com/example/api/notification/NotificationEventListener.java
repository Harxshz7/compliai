package com.example.api.notification;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.example.api.reminder.RemindersDueEvent;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;
import com.example.api.user.UserRoleRepository;
import com.example.api.workflow.Application;
import com.example.api.workflow.ApplicationRepository;
import com.example.api.workflow.WorkflowTransitionEvent;

/**
 * Turns domain events into notifications: reminders due today, workflow status
 * changes and queries raised by an officer.
 */
@Component
public class NotificationEventListener {

    private static final DateTimeFormatter DUE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final Set<String> OWNER_ROLES = Set.of("BUSINESS_OWNER", "ADMIN");

    private final NotificationService notificationService;
    private final AppUserRepository appUserRepository;
    private final UserRoleRepository userRoleRepository;
    private final ApplicationRepository applicationRepository;

    public NotificationEventListener(NotificationService notificationService,
            AppUserRepository appUserRepository,
            UserRoleRepository userRoleRepository,
            ApplicationRepository applicationRepository) {
        this.notificationService = notificationService;
        this.appUserRepository = appUserRepository;
        this.userRoleRepository = userRoleRepository;
        this.applicationRepository = applicationRepository;
    }

    @EventListener
    public void onRemindersDue(RemindersDueEvent event) {
        if (event.reminders() == null || event.reminders().isEmpty()) {
            return;
        }
        List<UUID> recipients = ownersAndAdmins(event.tenantId());
        if (recipients.isEmpty()) {
            return;
        }
        for (RemindersDueEvent.DueReminder reminder : event.reminders()) {
            String days = reminder.daysBefore() == 1 ? "1 day" : reminder.daysBefore() + " days";
            String subject = "Reminder: " + reminder.title() + " is due in " + days;
            String body = reminder.title() + " is due on "
                    + DUE_FORMAT.format(reminder.dueDate()) + " (" + days + " from now).";
            notificationService.publish(new NotificationRequest(
                    event.tenantId(),
                    NotificationEventType.REMINDER,
                    recipients,
                    subject,
                    body,
                    "/dashboard/calendar",
                    "REMINDER:" + reminder.reminderId()));
        }
    }

    @EventListener
    public void onWorkflowTransition(WorkflowTransitionEvent event) {
        Application application = applicationRepository
                .findByIdAndTenantId(event.applicationId(), event.tenantId())
                .orElse(null);
        String title = application == null ? "Application" : application.getTitle();

        boolean queryRaised = "QUERY_RAISED".equals(event.toState())
                || "RAISE_QUERY".equalsIgnoreCase(event.transitionCode());
        NotificationEventType eventType = queryRaised
                ? NotificationEventType.QUERY_RAISED
                : NotificationEventType.STATUS_CHANGE;

        List<UUID> recipients = new ArrayList<>();
        if (application != null && application.getCreatedBy() != null) {
            if (!application.getCreatedBy().equals(event.actorUserId())) {
                recipients.add(application.getCreatedBy());
            }
        } else {
            recipients.addAll(ownersAndAdmins(event.tenantId()));
        }
        if (recipients.isEmpty()) {
            return;
        }

        String subject;
        StringBuilder body = new StringBuilder();
        if (queryRaised) {
            subject = "Query raised on \"" + title + "\"";
            body.append("An officer raised a query on your application \"")
                    .append(title).append("\".");
        } else {
            subject = "Application status changed: " + event.toState();
            body.append("Your application \"").append(title).append("\" moved from ")
                    .append(event.fromState()).append(" to ").append(event.toState()).append(".");
        }
        if (event.comment() != null && !event.comment().isBlank()) {
            body.append("\n\n").append(event.comment());
        }
        body.append(queryRaised
                ? "\n\nOpen the application to respond."
                : "\n\nOpen the application for details.");

        notificationService.publish(new NotificationRequest(
                event.tenantId(),
                eventType,
                recipients,
                subject,
                body.toString(),
                "/dashboard/applications",
                null));
    }

    private List<UUID> ownersAndAdmins(UUID tenantId) {
        List<UUID> recipients = new ArrayList<>();
        for (AppUser user : appUserRepository.findByTenantId(tenantId)) {
            if (!"ACTIVE".equals(user.getStatus())) {
                continue;
            }
            List<String> roles = userRoleRepository.findRoleCodes(user.getId(), tenantId);
            if (roles.stream().anyMatch(OWNER_ROLES::contains)) {
                recipients.add(user.getId());
            }
        }
        return recipients;
    }
}
