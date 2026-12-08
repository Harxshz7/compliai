package com.example.api.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

class BusinessOnboardingApiTest extends IntegrationTestSupport {

    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";

    @Test
    void savesADraftAndResumesFromTheSavedStep() throws Exception {
        TokenResponse owner = register("Draft Tenant", uniqueEmail("draft"));

        JsonNode created = create(owner, Map.of(
                "name", "Draft Traders",
                "legalType", "Partnership",
                "onboardingStep", 2));

        assertThat(created.get("status").asText()).isEqualTo("DRAFT");
        assertThat(created.get("onboardingStep").asInt()).isEqualTo(2);
        String id = created.get("id").asText();

        JsonNode resumed = getBusiness(owner, id);
        assertThat(resumed.get("name").asText()).isEqualTo("Draft Traders");
        assertThat(resumed.get("legalType").asText()).isEqualTo("Partnership");

        JsonNode updated = update(owner, id, Map.of(
                "name", "Draft Traders",
                "legalType", "Partnership",
                "sector", "Retail",
                "onboardingStep", 3));

        assertThat(updated.get("status").asText()).isEqualTo("DRAFT");
        assertThat(updated.get("onboardingStep").asInt()).isEqualTo(3);
        assertThat(updated.get("sector").asText()).isEqualTo("Retail");
    }

    @Test
    void completingTheWizardActivatesTheProfile() throws Exception {
        TokenResponse owner = register("Finish Tenant", uniqueEmail("finish"));

        JsonNode body = create(owner, completeProfile());

        assertThat(body.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(body.get("onboardingStep").asInt()).isEqualTo(5);
        assertThat(body.get("gstin").asText()).isEqualTo(VALID_GSTIN);
        assertThat(body.get("employeeCount").asInt()).isEqualTo(42);
        assertThat(body.get("district").asText()).isEqualTo("Pune");
    }

    @Test
    void acceptsWellFormedRegistrations() throws Exception {
        TokenResponse owner = register("Registration Tenant", uniqueEmail("registration"));

        JsonNode body = create(owner, completeProfile());

        assertThat(body.get("pan").asText()).isEqualTo(VALID_PAN);
        assertThat(body.get("udyamNo").asText()).isEqualTo(VALID_UDYAM);
    }

    @Test
    void rejectsAGstinWithABadChecksum() throws Exception {
        TokenResponse owner = register("Bad GSTIN Tenant", uniqueEmail("bad-gstin"));

        // Same characters as a valid GSTIN with the check character changed.
        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of(
                                "name", "Checksum Traders",
                                "gstin", "27AAPFU0939F1ZX"))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("fields").get("gstin").asText()).contains("valid GSTIN");
    }

    @Test
    void rejectsARegistrationWithTheWrongShape() throws Exception {
        TokenResponse owner = register("Shape Tenant", uniqueEmail("shape"));

        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of(
                                "name", "Shape Traders",
                                "pan", "ABCDE1234",
                                "udyamNo", "UDYAM-1234"))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode fields = objectMapper.readTree(result.getResponse().getContentAsString()).get("fields");
        assertThat(fields.has("pan")).isTrue();
        assertThat(fields.has("udyamNo")).isTrue();
    }

    @Test
    void rejectsAGstinThatDoesNotContainThePan() throws Exception {
        TokenResponse owner = register("Mismatch Tenant", uniqueEmail("mismatch"));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", "Mismatch Traders");
        payload.put("gstin", VALID_GSTIN);
        payload.put("pan", "AAACR5055K");

        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode fields = objectMapper.readTree(result.getResponse().getContentAsString()).get("fields");
        assertThat(fields.get("gstin").asText()).contains("does not contain this PAN");
    }

    @Test
    void finishingWithoutTheRequiredStepsListsTheMissingFields() throws Exception {
        TokenResponse owner = register("Incomplete Tenant", uniqueEmail("incomplete"));

        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("name", "Incomplete Traders", "complete", true))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode fields = objectMapper.readTree(result.getResponse().getContentAsString()).get("fields");
        assertThat(fields.has("legalType")).isTrue();
        assertThat(fields.has("sector")).isTrue();
        assertThat(fields.has("employeeCount")).isTrue();
        assertThat(fields.has("turnoverRange")).isTrue();
        assertThat(fields.has("state")).isTrue();
        assertThat(fields.has("district")).isTrue();
    }

    @Test
    void rejectsASectorOutsideTheDropdown() throws Exception {
        TokenResponse owner = register("Sector Tenant", uniqueEmail("sector"));

        MvcResult result = mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of("name", "Sector Traders", "sector", "Space Mining"))))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode fields = objectMapper.readTree(result.getResponse().getContentAsString()).get("fields");
        assertThat(fields.get("sector").asText()).contains("sector from the list");
    }

    @Test
    void anotherTenantCannotReadOrUpdateTheBusiness() throws Exception {
        TokenResponse ownerA = register("Isolation A", uniqueEmail("isolation-a"));
        TokenResponse ownerB = register("Isolation B", uniqueEmail("isolation-b"));
        String id = create(ownerA, completeProfile()).get("id").asText();

        mockMvc.perform(get("/businesses/" + id).header(authorizationHeader(), bearer(ownerB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/businesses/" + id)
                        .header(authorizationHeader(), bearer(ownerB))
                        .contentType(JSON)
                        .content(json(completeProfile())))
                .andExpect(status().isNotFound());
    }

    @Test
    void offersTheDropdownValues() throws Exception {
        TokenResponse owner = register("Options Tenant", uniqueEmail("options"));

        MvcResult result = mockMvc.perform(get("/businesses/options")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("sectors")).isNotEmpty();
        assertThat(body.get("legalTypes")).isNotEmpty();
        assertThat(body.get("turnoverRanges")).isNotEmpty();
    }

    private Map<String, Object> completeProfile() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", "Complete Traders");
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

    private JsonNode update(TokenResponse tokens, String id, Map<String, ?> payload) throws Exception {
        MvcResult result = mockMvc.perform(put("/businesses/" + id)
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getBusiness(TokenResponse tokens, String id) throws Exception {
        MvcResult result = mockMvc.perform(get("/businesses/" + id)
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
