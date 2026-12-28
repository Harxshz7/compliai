package com.example.api.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Seeds a business (rule due dates) and document expiry dates, then checks the
 * reminders: right lead times, Asia/Kolkata dates, and no duplicates after a
 * second run.
 */
class ReminderApiTest extends IntegrationTestSupport {

    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void seededExpiriesCreateRemindersOnceWithoutDuplicates() throws Exception {
        TokenResponse owner = register("Reminder Tenant", uniqueEmail("reminders"));
        UUID tenantId = owner.user().tenantId();
        LocalDate today = LocalDate.now(IST);

        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        JsonNode checklist = getChecklist(owner, businessId);
        List<JsonNode> items = new ArrayList<>();
        checklist.get("items").forEach(items::add);
        assertThat(items).isNotEmpty();

        // A document that expires in 30 days gets all four reminders.
        LocalDate expiry = today.plusDays(30);
        UUID thirtyDayDoc = seedDocument(tenantId, items.get(0).get("id").asText(),
                "GSTIN registration certificate", expiry, 'a');
        // A document that expires in 10 days gets only the 7 and 1 day reminders,
        // because the 30 and 15 day reminder dates are already past.
        LocalDate nearExpiry = today.plusDays(10);
        UUID nearDoc = seedDocument(tenantId, items.get(1).get("id").asText(),
                "Factory licence", nearExpiry, 'b');

        JsonNode firstRun = run(owner);
        assertThat(firstRun.get("created").asInt()).isEqualTo(items.size() * 4 + 4 + 2);

        JsonNode reminders = getReminders(owner, today, today.plusDays(90));

        JsonNode thirtyDocReminders = remindersFor(reminders, thirtyDayDoc.toString());
        assertThat(thirtyDocReminders).hasSize(4);
        assertThat(leadTimes(thirtyDocReminders)).containsExactly(30, 15, 7, 1);
        for (JsonNode reminder : thirtyDocReminders) {
            assertThat(LocalDate.parse(reminder.get("dueDate").asText())).isEqualTo(expiry);
            assertThat(LocalDate.parse(reminder.get("remindOn").asText()))
                    .isEqualTo(expiry.minusDays(reminder.get("daysBefore").asInt()));
            assertThat(reminder.get("sourceType").asText()).isEqualTo(ReminderSourceType.DOCUMENT_EXPIRY);
        }

        JsonNode nearDocReminders = remindersFor(reminders, nearDoc.toString());
        assertThat(leadTimes(nearDocReminders)).containsExactly(7, 1);

        // Every open checklist item has one reminder per lead time, no repeats.
        for (JsonNode item : items) {
            JsonNode ruleReminders = remindersFor(reminders, item.get("id").asText());
            assertThat(ruleReminders).hasSize(4);
            assertThat(leadTimes(ruleReminders)).containsExactly(30, 15, 7, 1);
            for (JsonNode reminder : ruleReminders) {
                assertThat(reminder.get("sourceType").asText()).isEqualTo(ReminderSourceType.RULE_DUE);
                assertThat(LocalDate.parse(reminder.get("dueDate").asText()))
                        .isEqualTo(LocalDate.parse(item.get("dueDate").asText()));
            }
        }

        // A second run changes nothing.
        JsonNode secondRun = run(owner);
        assertThat(secondRun.get("created").asInt()).isZero();
        JsonNode afterSecondRun = getReminders(owner, today, today.plusDays(90));
        assertThat(afterSecondRun).hasSameSizeAs(reminders);
    }

    @Test
    void calendarEventsAndIcalExposeDueDatesAndRenewals() throws Exception {
        TokenResponse owner = register("Calendar Tenant", uniqueEmail("calendar"));
        UUID tenantId = owner.user().tenantId();
        LocalDate today = LocalDate.now(IST);

        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        JsonNode checklist = getChecklist(owner, businessId);
        String itemId = checklist.get("items").get(0).get("id").asText();
        UUID documentId = seedDocument(tenantId, itemId, "Trade licence", today.plusDays(5), 'c');

        MvcResult eventsResult = mockMvc.perform(get("/calendar/events")
                        .param("from", today.toString())
                        .param("to", today.plusDays(60).toString())
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode events = objectMapper.readTree(eventsResult.getResponse().getContentAsString());
        assertThat(events).isNotEmpty();

        JsonNode renewal = null;
        for (JsonNode event : events) {
            if (documentId.toString().equals(event.get("sourceId").asText())) {
                renewal = event;
            }
        }
        assertThat(renewal).isNotNull();
        assertThat(renewal.get("kind").asText()).isEqualTo(ReminderSourceType.DOCUMENT_EXPIRY);
        assertThat(renewal.get("status").asText()).isEqualTo("DUE_SOON");
        assertThat(renewal.get("date").asText()).isEqualTo(today.plusDays(5).toString());

        MvcResult icalResult = mockMvc.perform(get("/calendar.ics")
                        .param("from", today.toString())
                        .param("to", today.plusDays(60).toString())
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"compliance-calendar.ics\""))
                .andReturn();
        assertThat(icalResult.getResponse().getContentType()).startsWith("text/calendar");
        String ical = icalResult.getResponse().getContentAsString();
        assertThat(ical).startsWith("BEGIN:VCALENDAR");
        assertThat(ical).contains("END:VCALENDAR");
        assertThat(ical).contains("SUMMARY:Due soon: Renew Trade licence");
        assertThat(ical).contains("DTSTART;VALUE=DATE:" + today.plusDays(5).toString().replace("-", ""));
    }

    @Test
    void anotherTenantCannotSeeTheReminders() throws Exception {
        TokenResponse ownerA = register("Reminder A", uniqueEmail("reminder-a"));
        TokenResponse ownerB = register("Reminder B", uniqueEmail("reminder-b"));
        LocalDate today = LocalDate.now(IST);

        String businessId = create(ownerA, manufacturingProfile()).get("id").asText();
        JsonNode checklist = getChecklist(ownerA, businessId);
        seedDocument(ownerA.user().tenantId(), checklist.get("items").get(0).get("id").asText(),
                "Trade licence", today.plusDays(20), 'd');
        run(ownerA);

        JsonNode tenantBReminders = getReminders(ownerB, today, today.plusDays(90));
        assertThat(tenantBReminders).isEmpty();
    }

    private JsonNode run(TokenResponse tokens) throws Exception {
        MvcResult result = mockMvc.perform(post("/reminders/run")
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getReminders(TokenResponse tokens, LocalDate from, LocalDate to) throws Exception {
        MvcResult result = mockMvc.perform(get("/reminders")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode remindersFor(JsonNode reminders, String sourceId) {
        List<JsonNode> matches = new ArrayList<>();
        for (JsonNode reminder : reminders) {
            if (sourceId.equals(reminder.get("sourceId").asText())) {
                matches.add(reminder);
            }
        }
        JsonNode array = objectMapper.createArrayNode();
        matches.forEach(((com.fasterxml.jackson.databind.node.ArrayNode) array)::add);
        return array;
    }

    private List<Integer> leadTimes(JsonNode reminders) {
        List<Integer> days = new ArrayList<>();
        reminders.forEach(reminder -> days.add(reminder.get("daysBefore").asInt()));
        days.sort(Integer::compareTo);
        return days;
    }

    private UUID seedDocument(UUID tenantId, String checklistItemId, String type,
            LocalDate expiry, char hashChar) {
        String sha = String.valueOf(hashChar).repeat(64);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO documents (id, tenant_id, checklist_item_id, type, filename, "
                        + "mime, size, sha256, storage_key, status, expiry_date, version) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, 1)",
                id, tenantId, UUID.fromString(checklistItemId), type, type + ".pdf",
                "application/pdf", 1024L, sha, "seed/" + id + ".pdf", expiry);
        return id;
    }

    private Map<String, Object> manufacturingProfile() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", "Pune Precision Works");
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
        return payload;
    }

    private JsonNode create(TokenResponse tokens, Map<String, ?> payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getChecklist(TokenResponse tokens, String businessId) throws Exception {
        MvcResult result = mockMvc.perform(get("/businesses/" + businessId + "/checklist")
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
