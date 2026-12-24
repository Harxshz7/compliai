package com.example.api.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.extraction.ExtractionJobQueue;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

class ApplicationPreparationApiTest extends IntegrationTestSupport {

    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";
    private static final String QUERY_RAISED_STATE_ID = "a0000000-0000-0000-0000-000000000004";

    @MockBean
    private ExtractionJobQueue extractionJobQueue;

    @Test
    void prepareValidateSubmitAndTrackApplication() throws Exception {
        TokenResponse owner = register("Preparation Tenant", uniqueEmail("prepare"));
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        JsonNode checklist = getChecklist(owner, businessId);

        List<JsonNode> requiringItems = new ArrayList<>();
        for (JsonNode item : checklist.get("items")) {
            if (item.get("requiredDocuments").size() > 0) {
                requiringItems.add(item);
            }
        }
        assertThat(requiringItems).isNotEmpty();

        JsonNode linkedItem = requiringItems.get(0);
        String linkedItemId = linkedItem.get("id").asText();
        String linkedItemTitle = linkedItem.get("title").asText();
        String linkedDocId = uploadVerifiedDocument(owner, linkedItemId);

        // Create a draft application from the checklist item.
        JsonNode detail = createApplication(owner, Map.of("checklistItemId", linkedItemId));
        String applicationId = detail.get("application").get("id").asText();
        assertThat(detail.get("application").get("state").asText()).isEqualTo("DRAFT");
        assertThat(detail.get("application").get("checklistItemId").asText()).isEqualTo(linkedItemId);
        assertThat(detail.get("application").get("title").asText()).isEqualTo(linkedItemTitle);
        assertThat(detail.get("checklistItemRuleCode").asText())
                .isEqualTo(linkedItem.get("ruleCode").asText());
        assertThat(detail.get("attachedDocuments")).hasSize(1);
        assertThat(detail.get("attachedDocuments").get(0).get("documentId").asText())
                .isEqualTo(linkedDocId);
        assertThat(detail.get("attachedDocuments").get(0).get("verificationStatus").asText())
                .isEqualTo("VERIFIED");
        assertThat(detail.get("attachedDocuments").get(0).get("autoAttached").asBoolean()).isTrue();

        // Other required items have no verified document yet: report is not ready.
        JsonNode report = getReport(owner, applicationId);
        assertThat(report.get("state").asText()).isEqualTo("DRAFT");
        assertThat(report.get("ready").asBoolean()).isFalse();
        assertThat(checkByCode(report, "REQUIRED_DOCUMENTS").get("passed").asBoolean()).isFalse();
        assertThat(checkByCode(report, "SUBMITTABLE_STATE").get("passed").asBoolean()).isTrue();
        assertThat(checkByCode(report, "ALL_REQUIRED_DOCUMENTS_VERIFIED").get("passed").asBoolean())
                .isFalse();
        assertThat(requirementById(report, linkedItemId).get("satisfied").asBoolean()).isTrue();
        assertThat(requirementById(report, linkedItemId).get("verifiedDocuments")).hasSize(1);

        // Submit is blocked while the guard fails.
        mockMvc.perform(post("/applications/" + applicationId + "/submit")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("comment", "Too early"))))
                .andExpect(status().isUnprocessableEntity());

        // Verify a document for every remaining required item.
        for (int i = 1; i < requiringItems.size(); i++) {
            uploadVerifiedDocument(owner, requiringItems.get(i).get("id").asText());
        }

        JsonNode readyReport = getReport(owner, applicationId);
        assertThat(readyReport.get("ready").asBoolean()).isTrue();
        assertThat(readyReport.get("canSubmit").asBoolean()).isTrue();
        assertThat(checkByCode(readyReport, "REQUIRED_DOCUMENTS").get("passed").asBoolean()).isTrue();
        assertThat(checkByCode(readyReport, "ALL_REQUIRED_DOCUMENTS_VERIFIED").get("passed").asBoolean())
                .isTrue();

        // Submit the draft.
        MvcResult submitResult = mockMvc.perform(post("/applications/" + applicationId + "/submit")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("comment", "Ready for review"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode submitted = objectMapper.readTree(submitResult.getResponse().getContentAsString());
        assertThat(submitted.get("state").asText()).isEqualTo("SUBMITTED");

        // Comment is visible on the tracker timeline.
        MvcResult commentResult = mockMvc.perform(post("/applications/" + applicationId + "/comments")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("body", "All documents are uploaded."))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode comment = objectMapper.readTree(commentResult.getResponse().getContentAsString());
        assertThat(comment.get("kind").asText()).isEqualTo("COMMENT");
        assertThat(comment.get("body").asText()).isEqualTo("All documents are uploaded.");
        assertThat(comment.get("authorName").asText()).isEqualTo("Owner of Preparation Tenant");

        JsonNode timeline = getTimeline(owner, applicationId);
        assertThat(timeline).anyMatch(entry -> "STATE_CHANGE".equals(entry.get("type").asText())
                && "DRAFT".equals(entry.get("toState").asText())
                && "CREATE".equals(entry.get("transition").asText()));
        assertThat(timeline).anyMatch(entry -> "STATE_CHANGE".equals(entry.get("type").asText())
                && "DRAFT".equals(entry.get("fromState").asText())
                && "SUBMITTED".equals(entry.get("toState").asText())
                && "Ready for review".equals(entry.get("body").asText()));
        assertThat(timeline).anyMatch(entry -> "COMMENT".equals(entry.get("type").asText())
                && "All documents are uploaded.".equals(entry.get("body").asText()));

        // Query responses need an open query.
        mockMvc.perform(post("/applications/" + applicationId + "/query-responses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("body", "Not allowed yet"))))
                .andExpect(status().isBadRequest());

        jdbcTemplate.update("UPDATE applications SET current_state_id = ?::uuid WHERE id = ?::uuid",
                QUERY_RAISED_STATE_ID, applicationId);

        MvcResult responseResult = mockMvc.perform(
                        post("/applications/" + applicationId + "/query-responses")
                                .header(authorizationHeader(), bearer(owner))
                                .contentType(JSON)
                                .content(json(Map.of("body", "Corrected invoice attached."))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode response = objectMapper.readTree(responseResult.getResponse().getContentAsString());
        assertThat(response.get("kind").asText()).isEqualTo("QUERY_RESPONSE");

        JsonNode updatedTimeline = getTimeline(owner, applicationId);
        assertThat(updatedTimeline).anyMatch(entry ->
                "QUERY_RESPONSE".equals(entry.get("type").asText())
                        && "Corrected invoice attached.".equals(entry.get("body").asText()));

        // Another tenant cannot see or touch the application.
        TokenResponse other = register("Other Preparation Tenant", uniqueEmail("other-prepare"));
        mockMvc.perform(get("/applications/" + applicationId + "/detail")
                        .header(authorizationHeader(), bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/applications/" + applicationId + "/timeline")
                        .header(authorizationHeader(), bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/applications/" + applicationId + "/comments")
                        .header(authorizationHeader(), bearer(other))
                        .contentType(JSON)
                        .content(json(Map.of("body", "Sneaky comment"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/applications/from-checklist-item")
                        .header(authorizationHeader(), bearer(other))
                        .contentType(JSON)
                        .content(json(Map.of("checklistItemId", linkedItemId))))
                .andExpect(status().isNotFound());
    }

    @Test
    void createFromUnknownChecklistItemReturnsNotFound() throws Exception {
        TokenResponse owner = register("Unknown Item Tenant", uniqueEmail("unknown-item"));

        mockMvc.perform(post("/applications/from-checklist-item")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("checklistItemId",
                                "00000000-0000-0000-0000-000000000000"))))
                .andExpect(status().isNotFound());
    }

    private String uploadVerifiedDocument(TokenResponse tokens, String checklistItemId)
            throws Exception {
        byte[] bytes = ("%PDF-1.4 verified " + checklistItemId).getBytes(StandardCharsets.UTF_8);
        MvcResult result = mockMvc.perform(multipart("/documents")
                        .file(new MockMultipartFile("file", "document-" + checklistItemId + ".pdf",
                                "application/pdf", bytes))
                        .param("type", "supporting")
                        .param("checklistItemId", checklistItemId)
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isCreated())
                .andReturn();
        String documentId = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id").asText();
        jdbcTemplate.update(
                "UPDATE documents SET verification_status = 'VERIFIED' WHERE id = ?::uuid",
                documentId);
        return documentId;
    }

    private JsonNode createApplication(TokenResponse tokens, Map<String, ?> payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/applications/from-checklist-item")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getReport(TokenResponse tokens, String applicationId) throws Exception {
        MvcResult result = mockMvc.perform(get("/applications/" + applicationId + "/validation-report")
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getTimeline(TokenResponse tokens, String applicationId) throws Exception {
        MvcResult result = mockMvc.perform(get("/applications/" + applicationId + "/timeline")
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode checkByCode(JsonNode report, String code) {
        for (JsonNode check : report.get("checks")) {
            if (code.equals(check.get("code").asText())) {
                return check;
            }
        }
        throw new AssertionError("No validation check with code " + code);
    }

    private JsonNode requirementById(JsonNode report, String checklistItemId) {
        for (JsonNode requirement : report.get("requirements")) {
            if (checklistItemId.equals(requirement.get("checklistItemId").asText())) {
                return requirement;
            }
        }
        throw new AssertionError("No requirement for checklist item " + checklistItemId);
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
