package com.example.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.support.IntegrationTestSupport;

class RbacTest extends IntegrationTestSupport {

    @Test
    void ownerWithAllowedRoleCanReadMe() throws Exception {
        TokenResponse owner = register("Rbac Tenant", uniqueEmail("owner"));

        mockMvc.perform(get("/me").header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("BUSINESS_OWNER"));
    }

    @Test
    void authenticatedUserWithoutAnyAllowedRoleIsForbidden() throws Exception {
        String email = uniqueEmail("no-role");
        UUID tenantId = UUID.randomUUID();
        jdbcTemplate.update("insert into tenants (id, name) values (?, ?)", tenantId, "No Role Tenant");
        jdbcTemplate.update(
                "insert into users (id, tenant_id, email, full_name, password_hash) values (?, ?, ?, ?, ?)",
                UUID.randomUUID(), tenantId, email, "No Role", passwordEncoder.encode(DEFAULT_PASSWORD));

        TokenResponse tokens = login(email, DEFAULT_PASSWORD);
        assertThat(tokens.user().roles()).isEmpty();

        mockMvc.perform(get("/me").header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isForbidden());
    }

    @Test
    void requestWithoutAccessTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRequiresAuthentication() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/auth/logout")
                        .contentType(JSON)
                        .content(json(Map.of("refreshToken", "irrelevant"))))
                .andExpect(status().isUnauthorized());
    }
}
