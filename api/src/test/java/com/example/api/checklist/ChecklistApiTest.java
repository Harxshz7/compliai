package com.example.api.checklist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

class ChecklistApiTest extends IntegrationTestSupport {

    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";

    private static final List<String> MANUFACTURING_RULES = List.of(
            "GST_RETURNS",
            "TDS_RETURNS",
            "PF_REGISTRATION",
            "ESI_REGISTRATION",
            "FACTORY_LICENSE",
            "POLLUTION_CONSENT",
            "FIRE_SAFETY",
            "COMPANIES_ANNUAL_FILING",
            "PROFESSIONAL_TAX",
            "IMPORT_EXPORT_CODE");

    @Test
    void manufacturingBusinessGetsExpectedChecklistOnCompletion() throws Exception {
        TokenResponse owner = register("Manufacturing Tenant", uniqueEmail("manufacturing"));
        JsonNode business = create(owner, manufacturingProfile());
        String businessId = business.get("id").asText();

        JsonNode checklist = getChecklist(owner, businessId);

        assertThat(checklist.get("businessId").asText()).isEqualTo(businessId);
        List<String> codes = ruleCodes(checklist);
        assertThat(codes).containsExactlyInAnyOrderElementsOf(MANUFACTURING_RULES);
        assertThat(codes).hasSize(10);

        JsonNode factory = itemByCode(checklist, "FACTORY_LICENSE");
        assertThat(factory.get("title").asText()).isEqualTo("Obtain a factory licence");
        assertThat(factory.get("status").asText()).isEqualTo("PENDING");
        assertThat(factory.get("ruleId").asText()).isNotBlank();
        LocalDate expectedDue = LocalDate.now(ZoneOffset.UTC).plusDays(60);
        assertThat(LocalDate.parse(factory.get("dueDate").asText())).isEqualTo(expectedDue);
        List<String> docs = new ArrayList<>();
        factory.get("requiredDocuments").forEach(node -> docs.add(node.asText()));
        assertThat(docs).contains("Factory layout plan", "Land ownership or lease deed", "Safety management plan");

        JsonNode gst = itemByCode(checklist, "GST_RETURNS");
        assertThat(gst.get("requiredDocuments")).hasSize(2);
        assertThat(gst.get("status").asText()).isEqualTo("PENDING");
        assertThat(gst.get("completedAt").isNull()).isTrue();
    }

    @Test
    void draftBusinessHasNoChecklistYet() throws Exception {
        TokenResponse owner = register("Draft Checklist Tenant", uniqueEmail("draft-checklist"));
        JsonNode created = create(owner, Map.of("name", "Draft Works", "sector", "Manufacturing"));
        String businessId = created.get("id").asText();

        mockMvc.perform(get("/businesses/" + businessId + "/checklist")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchMarksAnItemCompletedAndBackToPending() throws Exception {
        TokenResponse owner = register("Patch Tenant", uniqueEmail("patch"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        String itemId = itemByCode(getChecklist(owner, businessId), "PF_REGISTRATION").get("id").asText();

        JsonNode completed = patchItem(owner, itemId, Map.of("status", "COMPLETED"));
        assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(completed.get("completedAt").isNull()).isFalse();

        JsonNode reopened = patchItem(owner, itemId, Map.of("status", "in_progress"));
        assertThat(reopened.get("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(reopened.get("completedAt").isNull()).isTrue();
    }

    @Test
    void patchCanChangeTheDueDate() throws Exception {
        TokenResponse owner = register("Due Date Tenant", uniqueEmail("due-date"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        String itemId = itemByCode(getChecklist(owner, businessId), "ESI_REGISTRATION").get("id").asText();

        JsonNode updated = patchItem(owner, itemId, Map.of("dueDate", "2027-01-31"));
        assertThat(updated.get("dueDate").asText()).isEqualTo("2027-01-31");
        assertThat(updated.get("status").asText()).isEqualTo("PENDING");
    }

    @Test
    void patchRejectsAnUnknownStatus() throws Exception {
        TokenResponse owner = register("Bad Status Tenant", uniqueEmail("bad-status"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        String itemId = itemByCode(getChecklist(owner, businessId), "GST_RETURNS").get("id").asText();

        MvcResult result = mockMvc.perform(patch("/checklist-items/" + itemId)
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("status", "DONE"))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode fields = objectMapper.readTree(result.getResponse().getContentAsString()).get("fields");
        assertThat(fields.has("status")).isTrue();
    }

    @Test
    void patchRejectsAnEmptyBody() throws Exception {
        TokenResponse owner = register("Empty Patch Tenant", uniqueEmail("empty-patch"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        String itemId = itemByCode(getChecklist(owner, businessId), "GST_RETURNS").get("id").asText();

        mockMvc.perform(patch("/checklist-items/" + itemId)
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void patchUnknownItemReturnsNotFound() throws Exception {
        TokenResponse owner = register("Missing Item Tenant", uniqueEmail("missing-item"));

        mockMvc.perform(patch("/checklist-items/00000000-0000-0000-0000-000000000000")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("status", "COMPLETED"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileChangeDiffsTheChecklistInsteadOfOverwritingIt() throws Exception {
        TokenResponse owner = register("Regenerate Tenant", uniqueEmail("regenerate"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();

        JsonNode before = getChecklist(owner, businessId);
        String annualFilingId = itemByCode(before, "COMPANIES_ANNUAL_FILING").get("id").asText();
        String professionalTaxId = itemByCode(before, "PROFESSIONAL_TAX").get("id").asText();
        patchItem(owner, annualFilingId, Map.of("status", "COMPLETED"));
        patchItem(owner, professionalTaxId, Map.of("status", "IN_PROGRESS"));

        // Switch to a small retail business without GSTIN or Udyam.
        Map<String, Object> retail = new LinkedHashMap<>();
        retail.put("name", "Retail Corner");
        retail.put("legalType", "Private Limited Company");
        retail.put("sector", "Retail");
        retail.put("employeeCount", 5);
        retail.put("turnoverRange", "0-5 Cr");
        retail.put("state", "Maharashtra");
        retail.put("district", "Pune");
        retail.put("onboardingStep", 5);
        retail.put("complete", true);

        mockMvc.perform(put("/businesses/" + businessId)
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(retail)))
                .andExpect(status().isOk());

        JsonNode after = getChecklist(owner, businessId);
        assertThat(ruleCodes(after)).containsExactlyInAnyOrder(
                "MSME_UDYAM", "COMPANIES_ANNUAL_FILING", "PROFESSIONAL_TAX", "TRADE_LICENSE");

        // Kept items keep their id, status and due date.
        JsonNode keptAnnual = itemByCode(after, "COMPANIES_ANNUAL_FILING");
        assertThat(keptAnnual.get("id").asText()).isEqualTo(annualFilingId);
        assertThat(keptAnnual.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(keptAnnual.get("dueDate").asText())
                .isEqualTo(itemByCode(before, "COMPANIES_ANNUAL_FILING").get("dueDate").asText());

        JsonNode keptTax = itemByCode(after, "PROFESSIONAL_TAX");
        assertThat(keptTax.get("id").asText()).isEqualTo(professionalTaxId);
        assertThat(keptTax.get("status").asText()).isEqualTo("IN_PROGRESS");

        // Removed items are gone; new items appear as PENDING.
        assertThat(ruleCodes(after)).doesNotContain("FACTORY_LICENSE", "GST_RETURNS", "ESI_REGISTRATION");
        assertThat(itemByCode(after, "TRADE_LICENSE").get("status").asText()).isEqualTo("PENDING");
        assertThat(itemByCode(after, "MSME_UDYAM").get("status").asText()).isEqualTo("PENDING");
    }

    @Test
    void regeneratingWithTheSameProfileKeepsEveryItem() throws Exception {
        TokenResponse owner = register("Stable Tenant", uniqueEmail("stable"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        JsonNode before = getChecklist(owner, businessId);
        String itemId = itemByCode(before, "GST_RETURNS").get("id").asText();
        patchItem(owner, itemId, Map.of("status", "WAIVED"));

        mockMvc.perform(put("/businesses/" + businessId)
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(manufacturingProfile())))
                .andExpect(status().isOk());

        JsonNode after = getChecklist(owner, businessId);
        assertThat(ruleCodes(after)).containsExactlyInAnyOrderElementsOf(MANUFACTURING_RULES);
        JsonNode gst = itemByCode(after, "GST_RETURNS");
        assertThat(gst.get("id").asText()).isEqualTo(itemId);
        assertThat(gst.get("status").asText()).isEqualTo("WAIVED");
    }

    @Test
    void anotherTenantCannotReadOrPatchTheChecklist() throws Exception {
        TokenResponse ownerA = register("Checklist A", uniqueEmail("checklist-a"));
        TokenResponse ownerB = register("Checklist B", uniqueEmail("checklist-b"));
        String businessId = create(ownerA, manufacturingProfile()).get("id").asText();
        String itemId = itemByCode(getChecklist(ownerA, businessId), "GST_RETURNS").get("id").asText();

        mockMvc.perform(get("/businesses/" + businessId + "/checklist")
                        .header(authorizationHeader(), bearer(ownerB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/checklist-items/" + itemId)
                        .header(authorizationHeader(), bearer(ownerB))
                        .contentType(JSON)
                        .content(json(Map.of("status", "COMPLETED"))))
                .andExpect(status().isNotFound());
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

    private JsonNode patchItem(TokenResponse tokens, String itemId, Map<String, ?> payload) throws Exception {
        MvcResult result = mockMvc.perform(patch("/checklist-items/" + itemId)
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private List<String> ruleCodes(JsonNode checklist) {
        List<String> codes = new ArrayList<>();
        checklist.get("items").forEach(item -> codes.add(item.get("ruleCode").asText()));
        return codes;
    }

    private JsonNode itemByCode(JsonNode checklist, String code) {
        for (JsonNode item : checklist.get("items")) {
            if (code.equals(item.get("ruleCode").asText())) {
                return item;
            }
        }
        throw new AssertionError("No checklist item with rule code " + code);
    }
}
