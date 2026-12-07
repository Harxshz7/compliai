package com.example.api.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

class BusinessApiTest extends IntegrationTestSupport {

    @Test
    void listsOnlyTheCallersTenant() throws Exception {
        TokenResponse tenantA = register("Business Tenant A", uniqueEmail("business-a"));
        TokenResponse tenantB = register("Business Tenant B", uniqueEmail("business-b"));

        insertBusiness(tenantA.user().tenantId(), "Alpha Traders");
        insertBusiness(tenantA.user().tenantId(), "Aster Logistics");
        insertBusiness(tenantB.user().tenantId(), "Beta Supplies");

        MvcResult result = mockMvc.perform(get("/businesses")
                        .header(authorizationHeader(), bearer(tenantA)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body).hasSize(2);
        assertThat(body).extracting(node -> node.get("name").asText())
                .containsExactly("Alpha Traders", "Aster Logistics");
    }

    @Test
    void userWithoutAnAllowedRoleIsForbidden() throws Exception {
        String email = uniqueEmail("business-no-role");
        UUID tenantId = UUID.randomUUID();
        jdbcTemplate.update("insert into tenants (id, name) values (?, ?)", tenantId, "No Role Tenant");
        jdbcTemplate.update(
                "insert into users (id, tenant_id, email, full_name, password_hash) values (?, ?, ?, ?, ?)",
                UUID.randomUUID(), tenantId, email, "No Role", passwordEncoder.encode(DEFAULT_PASSWORD));

        TokenResponse tokens = login(email, DEFAULT_PASSWORD);

        mockMvc.perform(get("/businesses").header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isForbidden());
    }

    @Test
    void requestWithoutAccessTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/businesses"))
                .andExpect(status().isUnauthorized());
    }

    private void insertBusiness(UUID tenantId, String name) {
        jdbcTemplate.update(
                "insert into businesses (tenant_id, name, sector) values (?, ?, ?)",
                tenantId, name, "Retail");
    }
}
