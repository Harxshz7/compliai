package com.example.api.officer;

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
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.extraction.ExtractionJobQueue;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

class OfficerDashboardApiTest extends IntegrationTestSupport {

    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";

    @MockBean
    private ExtractionJobQueue extractionJobQueue;

    @Test
    void officerProcessesAnApplicationEndToEnd() throws Exception {
        TokenResponse owner = register("Officer Tenant", uniqueEmail("officer-owner"));
        UUID tenantId = owner.user().tenantId();
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        JsonNode checklist = getChecklist(owner, businessId);

        List<JsonNode> requiringItems = new ArrayList<>();
        for (JsonNode item : checklist.get("items")) {
            if (item.get("requiredDocuments").size() > 0) {
                requiringItems.add(item);
            }
        }
        assertThat(requiringItems).isNotEmpty();

        String linkedItemId = requiringItems.get(0).get("id").asText();
        String documentId = uploadVerifiedDocument(owner, linkedItemId);
        for (int i = 1; i < requiringItems.size(); i++) {
            uploadVerifiedDocument(owner, requiringItems.get(i).get("id").asText());
        }
        jdbcTemplate.update(
                "UPDATE documents SET extracted_fields = CAST(? AS jsonb), "
                        + "confidence = CAST(? AS jsonb) WHERE id = ?::uuid",
                "{\"gstin\":\"" + VALID_GSTIN + "\",\"legal_name\":\"Pune Precision Works\"}",
                "{\"gstin\":0.97,\"legal_name\":0.91}",
                documentId);

        JsonNode detail = createApplication(owner, Map.of("checklistItemId", linkedItemId));
        String applicationId = detail.get("application").get("id").asText();
        String department = jdbcTemplate.queryForObject(
                "SELECT department FROM applications WHERE id = ?::uuid",
                String.class, applicationId);
        assertThat(department).isNotBlank();

        submit(owner, applicationId);

        // Staff accounts in two departments.
        TokenResponse head = staff(tenantId, "DEPT_HEAD", department);
        TokenResponse officer = staff(tenantId, "OFFICER", department);
        String otherDepartment = "FSSAI".equals(department) ? "GST" : "FSSAI";
        TokenResponse otherHead = staff(tenantId, "DEPT_HEAD", otherDepartment);

        // The department queue shows the submitted application, other departments do not.
        JsonNode headQueue = queue(head);
        assertThat(headQueue).hasSize(1);
        assertThat(headQueue.get(0).get("id").asText()).isEqualTo(applicationId);
        assertThat(headQueue.get(0).get("department").asText()).isEqualTo(department);
        assertThat(queue(otherHead).size()).isZero();

        // An officer sees nothing before assignment.
        assertThat(queue(officer).size()).isZero();

        // A department head assigns the application to the officer.
        MvcResult assigned = mockMvc.perform(post("/officer/applications/bulk-assign")
                        .header(authorizationHeader(), bearer(head))
                        .contentType(JSON)
                        .content(json(Map.of(
                                "applicationIds", List.of(applicationId),
                                "officerId", officer.user().id().toString()))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode assignResult = objectMapper.readTree(
                assigned.getResponse().getContentAsString());
        assertThat(assignResult.get("assignedCount").asInt()).isEqualTo(1);
        assertThat(queue(officer).size()).isEqualTo(1);

        // Review shows the document with its extracted fields.
        JsonNode review = review(officer, applicationId);
        assertThat(review.get("documents")).hasSize(1);
        assertThat(review.get("documents").get(0).get("extractedFields").get("gstin").asText())
                .isEqualTo(VALID_GSTIN);
        assertThat(review.get("availableActions")).anyMatch(
                action -> "START_REVIEW".equals(action.asText()));

        // Start review, then raise a query with a templated reason.
        act(officer, applicationId, "START_REVIEW", null, null);
        JsonNode queried = act(officer, applicationId, "RAISE_QUERY",
                "MISSING_DOCUMENT", "Please upload the latest certificate.");
        assertThat(queried.get("state").asText()).isEqualTo("QUERY_RAISED");

        // The business sees the state and the reason on its tracker.
        MvcResult ownerDetail = mockMvc.perform(get("/applications/" + applicationId + "/detail")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode ownerView = objectMapper.readTree(ownerDetail.getResponse().getContentAsString());
        assertThat(ownerView.get("application").get("state").asText())
                .isEqualTo("QUERY_RAISED");

        MvcResult ownerTimeline = mockMvc.perform(get("/applications/" + applicationId + "/timeline")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode timeline = objectMapper.readTree(ownerTimeline.getResponse().getContentAsString());
        assertThat(timeline).anyMatch(entry ->
                "STATE_CHANGE".equals(entry.get("type").asText())
                        && "QUERY_RAISED".equals(entry.get("toState").asText())
                        && entry.get("body").asText().contains("Document missing"));

        // The business responds, resubmits, and the officer reviews again.
        mockMvc.perform(post("/applications/" + applicationId + "/query-responses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("body", "New certificate uploaded."))))
                .andExpect(status().isCreated());
        submit(owner, applicationId);
        act(officer, applicationId, "START_REVIEW", null, null);

        JsonNode approved = act(officer, applicationId, "APPROVE", null, "Documents look correct.");
        assertThat(approved.get("state").asText()).isEqualTo("APPROVED");

        // The business sees the approval.
        MvcResult finalDetail = mockMvc.perform(get("/applications/" + applicationId + "/detail")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode finalView = objectMapper.readTree(finalDetail.getResponse().getContentAsString());
        assertThat(finalView.get("application").get("state").asText()).isEqualTo("APPROVED");
        assertThat(finalView.get("application").get("terminal").asBoolean()).isTrue();

        // Another department cannot open the application.
        mockMvc.perform(get("/officer/applications/" + applicationId + "/review")
                        .header(authorizationHeader(), bearer(otherHead)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bulkAssignRejectsAnOfficerFromAnotherDepartment() throws Exception {
        TokenResponse owner = register("Assign Tenant", uniqueEmail("assign-owner"));
        UUID tenantId = owner.user().tenantId();
        String businessId = create(owner, manufacturingProfile()).get("id").asText();
        JsonNode checklist = getChecklist(owner, businessId);

        String itemId = null;
        for (JsonNode item : checklist.get("items")) {
            if (item.get("requiredDocuments").size() > 0) {
                itemId = item.get("id").asText();
                break;
            }
        }
        assertThat(itemId).isNotNull();
        for (JsonNode item : checklist.get("items")) {
            if (item.get("requiredDocuments").size() > 0) {
                uploadVerifiedDocument(owner, item.get("id").asText());
            }
        }
        JsonNode detail = createApplication(owner, Map.of("checklistItemId", itemId));
        String applicationId = detail.get("application").get("id").asText();
        submit(owner, applicationId);
        String department = jdbcTemplate.queryForObject(
                "SELECT department FROM applications WHERE id = ?::uuid",
                String.class, applicationId);

        TokenResponse head = staff(tenantId, "DEPT_HEAD", department);
        String otherDepartment = "FSSAI".equals(department) ? "GST" : "FSSAI";
        TokenResponse otherOfficer = staff(tenantId, "OFFICER", otherDepartment);

        mockMvc.perform(post("/officer/applications/bulk-assign")
                        .header(authorizationHeader(), bearer(head))
                        .contentType(JSON)
                        .content(json(Map.of(
                                "applicationIds", List.of(applicationId),
                                "officerId", otherOfficer.user().id().toString()))))
                .andExpect(status().isBadRequest());
    }

    private JsonNode queue(TokenResponse tokens) throws Exception {
        MvcResult result = mockMvc.perform(get("/officer/queue")
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode review(TokenResponse tokens, String applicationId) throws Exception {
        MvcResult result = mockMvc.perform(
                        get("/officer/applications/" + applicationId + "/review")
                                .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode act(TokenResponse tokens, String applicationId, String action,
            String reasonCode, String comment) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        if (reasonCode != null) {
            payload.put("reasonCode", reasonCode);
        }
        if (comment != null) {
            payload.put("comment", comment);
        }
        MvcResult result = mockMvc.perform(
                        post("/officer/applications/" + applicationId + "/actions")
                                .header(authorizationHeader(), bearer(tokens))
                                .contentType(JSON)
                                .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void submit(TokenResponse tokens, String applicationId) throws Exception {
        mockMvc.perform(post("/applications/" + applicationId + "/submit")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(Map.of("comment", "Ready for review"))))
                .andExpect(status().isOk());
    }

    private TokenResponse staff(UUID tenantId, String role, String department)
            throws Exception {
        String email = uniqueEmail(role.toLowerCase() + "-" + department.toLowerCase());
        UUID roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE tenant_id IS NULL AND code = ?",
                UUID.class, role);
        UUID userId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, tenant_id, email, full_name, status, password_hash, department) "
                        + "VALUES (?::uuid, ?::uuid, ?, ?, 'ACTIVE', ?, ?)",
                userId.toString(), tenantId.toString(), email,
                role + " " + department, passwordEncoder.encode(DEFAULT_PASSWORD), department);
        jdbcTemplate.update(
                "INSERT INTO user_roles (user_id, role_id, tenant_id) "
                        + "VALUES (?::uuid, ?::uuid, ?::uuid)",
                userId.toString(), roleId.toString(), tenantId.toString());
        return login(email, DEFAULT_PASSWORD);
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

    private JsonNode createApplication(TokenResponse tokens, Map<String, ?> payload)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/applications/from-checklist-item")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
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
}
