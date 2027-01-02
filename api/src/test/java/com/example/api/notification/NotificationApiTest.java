package com.example.api.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.security.TenantContext;
import com.example.api.support.IntegrationTestSupport;
import com.example.api.workflow.WorkflowTransitionEvent;
import com.fasterxml.jackson.databind.JsonNode;

class NotificationApiTest extends IntegrationTestSupport {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";
    private static final Pattern UNSUBSCRIBE_LINK =
            Pattern.compile("href=\"([^\"]*notifications/unsubscribe[^\"]*)\"");

    @MockBean
    private JavaMailSender mailSender;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    private final List<MimeMessage> sent = new CopyOnWriteArrayList<>();
    private final List<String> sentHtml = new CopyOnWriteArrayList<>();
    private final AtomicInteger mailFailures = new AtomicInteger(0);

    @DynamicPropertySource
    static void fastDispatch(DynamicPropertyRegistry registry) {
        registry.add("app.notifications.dispatch-interval-ms", () -> "100");
        registry.add("app.notifications.retry.base-delay", () -> "PT0.1S");
        registry.add("app.notifications.retry.max-delay", () -> "PT1S");
    }

    @BeforeEach
    void setUpMail() throws Exception {
        sent.clear();
        sentHtml.clear();
        mailFailures.set(0);
        when(mailSender.createMimeMessage()).thenAnswer(invocation ->
                new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(invocation -> {
            if (mailFailures.getAndUpdate(value -> Math.max(0, value - 1)) > 0) {
                throw new MailSendException("SMTP unavailable");
            }
            MimeMessage message = invocation.getArgument(0);
            sent.add(message);
            sentHtml.add(htmlOf(message));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void queryRaisedSendsEmailTracksDeliveryInboxPreferencesAndUnsubscribe() throws Exception {
        TokenResponse owner = register("Notify Tenant", uniqueEmail("notify"));
        UUID tenantId = owner.user().tenantId();
        String applicationId = createApplication(owner, "GST filing");

        publishTransition(tenantId, applicationId, "UNDER_REVIEW", "QUERY_RAISED",
                "RAISE_QUERY", "QUERY_RAISED", "Please upload the invoice");

        await(() -> sent.size() >= 1, Duration.ofSeconds(5));
        assertThat(sent).hasSize(1);
        MimeMessage email = sent.get(0);
        assertThat(email.getAllRecipients()[0].toString()).isEqualTo(owner.user().email());
        assertThat(email.getSubject()).isEqualTo("Query raised on \"GST filing\"");
        String html = sentHtml.get(0);
        assertThat(html).contains("Please upload the invoice");
        assertThat(html).contains("/dashboard/applications");

        Matcher matcher = UNSUBSCRIBE_LINK.matcher(html);
        assertThat(matcher.find()).isTrue();
        String unsubscribeUrl = matcher.group(1).replace("&amp;", "&");
        assertThat(unsubscribeUrl).contains("/notifications/unsubscribe?token=");

        // In-app inbox shows the notification with both deliveries.
        JsonNode inbox = getJson("/notifications", owner);
        assertThat(inbox).hasSize(1);
        JsonNode notification = inbox.get(0);
        assertThat(notification.get("eventType").asText()).isEqualTo("QUERY_RAISED");
        assertThat(notification.get("read").asBoolean()).isFalse();
        assertThat(deliveryStatus(notification, "EMAIL")).isEqualTo("SENT");
        assertThat(deliveryStatus(notification, "IN_APP")).isEqualTo("SENT");

        MvcResult count = mockMvc.perform(get("/notifications/unread-count")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(count.getResponse().getContentAsString())
                .get("count").asInt()).isEqualTo(1);

        mockMvc.perform(post("/notifications/" + notification.get("id").asText() + "/read")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isNoContent());
        JsonNode afterRead = getJson("/notifications/unread-count", owner);
        assertThat(afterRead.get("count").asInt()).isZero();

        // Preferences show defaults and can be updated per event and channel.
        JsonNode preferences = getJson("/notifications/preferences", owner);
        assertThat(preference(preferences, "STATUS_CHANGE", "IN_APP")).isTrue();
        assertThat(preference(preferences, "REMINDER", "WHATSAPP")).isFalse();

        Map<String, Object> update = new LinkedHashMap<>();
        update.put("phone", "+91 98765 43210");
        update.put("preferences", List.of(
                Map.of("eventType", "STATUS_CHANGE", "channel", "IN_APP", "enabled", false)));
        mockMvc.perform(put("/notifications/preferences")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(update)))
                .andExpect(status().isOk());
        JsonNode updated = getJson("/notifications/preferences", owner);
        assertThat(preference(updated, "STATUS_CHANGE", "IN_APP")).isFalse();
        assertThat(updated.get("phone").asText()).isEqualTo("+91 98765 43210");

        // Status change with IN_APP off still sends email but stays out of the bell.
        publishTransition(tenantId, applicationId, "UNDER_REVIEW", "APPROVED",
                "APPROVE", "APPROVED", "Looks good");
        await(() -> sent.size() >= 2, Duration.ofSeconds(5));
        assertThat(sent.get(1).getSubject()).isEqualTo("Application status changed: APPROVED");
        JsonNode inboxAfterStatus = getJson("/notifications", owner);
        assertThat(inboxAfterStatus).hasSize(1);

        // The public unsubscribe link turns EMAIL off for QUERY_RAISED.
        mockMvc.perform(get(unsubscribeUrl))
                .andExpect(status().isOk());
        JsonNode afterUnsubscribe = getJson("/notifications/preferences", owner);
        assertThat(preference(afterUnsubscribe, "QUERY_RAISED", "EMAIL")).isFalse();

        publishTransition(tenantId, applicationId, "UNDER_REVIEW", "QUERY_RAISED",
                "RAISE_QUERY", "QUERY_RAISED", "Second query");
        sleep(500);
        assertThat(sent).hasSize(2);
    }

    @Test
    void reminderRunSendsReminderEmail() throws Exception {
        TokenResponse owner = register("Reminder Mail Tenant", uniqueEmail("reminder-mail"));
        UUID tenantId = owner.user().tenantId();
        LocalDate today = LocalDate.now(IST);

        String businessId = createBusiness(owner);
        JsonNode checklist = getJson("/businesses/" + businessId + "/checklist", owner);
        String itemId = checklist.get("items").get(0).get("id").asText();
        seedDocument(tenantId, itemId, "Trade licence", today.plusDays(1), 'a');

        mockMvc.perform(post("/reminders/run")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk());

        await(() -> sent.stream().anyMatch(message -> {
            try {
                return message.getSubject() != null
                        && message.getSubject().contains("Renew Trade licence");
            } catch (Exception ex) {
                return false;
            }
        }), Duration.ofSeconds(5));
        int index = -1;
        for (int i = 0; i < sent.size(); i++) {
            if (sent.get(i).getSubject() != null
                    && sent.get(i).getSubject().contains("Renew Trade licence")) {
                index = i;
            }
        }
        assertThat(index).isGreaterThanOrEqualTo(0);
        assertThat(sent.get(index).getSubject())
                .isEqualTo("Reminder: Renew Trade licence is due in 1 day");
        assertThat(sentHtml.get(index)).contains("Unsubscribe from reminder emails");

        await(() -> {
            try {
                for (JsonNode item : getJson("/notifications", owner)) {
                    if ("REMINDER".equals(item.get("eventType").asText())
                            && item.get("subject").asText().contains("Renew Trade licence")) {
                        return "SENT".equals(deliveryStatus(item, "EMAIL"));
                    }
                }
                return false;
            } catch (Exception ex) {
                return false;
            }
        }, Duration.ofSeconds(5));
        JsonNode inbox = getJson("/notifications", owner);
        boolean reminder = false;
        for (JsonNode item : inbox) {
            if ("REMINDER".equals(item.get("eventType").asText())
                    && item.get("subject").asText().contains("Renew Trade licence")) {
                reminder = true;
                assertThat(deliveryStatus(item, "EMAIL")).isEqualTo("SENT");
            }
        }
        assertThat(reminder).isTrue();

        // Running the planner again does not send the reminder twice.
        sleep(500);
        int countAfterFirstRun = sent.size();
        mockMvc.perform(post("/reminders/run")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk());
        sleep(500);
        assertThat(sent).hasSize(countAfterFirstRun);
    }

    @Test
    void failedEmailIsRetriedWithBackoffThenSent() throws Exception {
        TokenResponse owner = register("Retry Tenant", uniqueEmail("retry"));
        UUID tenantId = owner.user().tenantId();
        String applicationId = createApplication(owner, "Retry application");

        mailFailures.set(1);

        publishTransition(tenantId, applicationId, "UNDER_REVIEW", "APPROVED",
                "APPROVE", "APPROVED", null);

        await(() -> {
            try {
                JsonNode inbox = getJson("/notifications", owner);
                if (inbox.isEmpty()) {
                    return false;
                }
                JsonNode delivery = delivery(inbox.get(0), "EMAIL");
                return delivery != null
                        && "SENT".equals(delivery.get("status").asText())
                        && delivery.get("attempts").asInt() >= 2;
            } catch (Exception ex) {
                return false;
            }
        }, Duration.ofSeconds(8));
        assertThat(sent).hasSize(1);
    }

    private void publishTransition(UUID tenantId, String applicationId, String fromState,
            String toState, String transitionCode, String eventType, String comment) {
        TenantContext.set(tenantId);
        try {
            eventPublisher.publishEvent(new WorkflowTransitionEvent(
                    eventType,
                    transitionCode,
                    "APPLICATION",
                    UUID.fromString(applicationId),
                    tenantId,
                    fromState,
                    toState,
                    UUID.randomUUID(),
                    List.of("OFFICER"),
                    comment,
                    Instant.now()));
        } finally {
            TenantContext.clear();
        }
    }

    private String createApplication(TokenResponse owner, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/applications")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("title", title))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id").asText();
    }

    private JsonNode getJson(String path, TokenResponse tokens) throws Exception {
        MvcResult result = mockMvc.perform(get(path)
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private static JsonNode delivery(JsonNode notification, String channel) {
        for (JsonNode delivery : notification.get("deliveries")) {
            if (channel.equals(delivery.get("channel").asText())) {
                return delivery;
            }
        }
        return null;
    }

    private static String deliveryStatus(JsonNode notification, String channel) {
        JsonNode delivery = delivery(notification, channel);
        return delivery == null ? null : delivery.get("status").asText();
    }

    private static boolean preference(JsonNode preferences, String eventType, String channel) {
        for (JsonNode item : preferences.get("preferences")) {
            if (eventType.equals(item.get("eventType").asText())
                    && channel.equals(item.get("channel").asText())) {
                return item.get("enabled").asBoolean();
            }
        }
        return false;
    }

    private static String htmlOf(MimeMessage message) throws Exception {
        return extractBody(message.getContent());
    }

    private static String extractBody(Object content) throws Exception {
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof jakarta.mail.Multipart multipart) {
            StringBuilder body = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                body.append(extractBody(multipart.getBodyPart(i).getContent()));
            }
            return body.toString();
        }
        return "";
    }

    private static void await(BooleanSupplier condition, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            sleep(50);
        }
        assertThat(condition.getAsBoolean()).as("condition within " + timeout).isTrue();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private String createBusiness(TokenResponse tokens) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", "Notify Works");
        payload.put("legalType", "Private Limited Company");
        payload.put("sector", "Manufacturing");
        payload.put("employeeCount", 42);
        payload.put("turnoverRange", "5-20 Cr");
        payload.put("state", "Maharashtra");
        payload.put("district", "Pune");
        payload.put("gstin", VALID_GSTIN);
        payload.put("pan", VALID_PAN);
        payload.put("udyamNo", VALID_UDYAM);
        payload.put("onboardingStep", 5);
        payload.put("complete", true);
        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id").asText();
    }

    private void seedDocument(UUID tenantId, String checklistItemId, String type,
            LocalDate expiry, char hashChar) {
        String sha = String.valueOf(hashChar).repeat(64);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO documents (id, tenant_id, checklist_item_id, type, filename, "
                        + "mime, size, sha256, storage_key, status, expiry_date, version) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, 1)",
                id, tenantId, UUID.fromString(checklistItemId), type, type + ".pdf",
                "application/pdf", 1024L, sha, "seed/" + id + ".pdf", expiry);
    }
}
