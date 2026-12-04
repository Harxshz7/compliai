package com.example.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.business.Business;
import com.example.api.business.BusinessRepository;
import com.example.api.security.TenantContext;
import com.example.api.support.IntegrationTestSupport;
import com.example.api.user.AppUserRepository;

class TenantIsolationTest extends IntegrationTestSupport {

    @Autowired
    private BusinessRepository businessRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Test
    void queriesAreScopedToTheTenantInContext() throws Exception {
        TokenResponse tenantA = register("Tenant A", uniqueEmail("owner-a"));
        TokenResponse tenantB = register("Tenant B", uniqueEmail("owner-b"));

        UUID businessA = insertBusiness(tenantA.user().tenantId(), "A Corp");
        UUID businessB = insertBusiness(tenantB.user().tenantId(), "B Corp");

        TenantContext.set(tenantA.user().tenantId());
        try {
            assertThat(businessRepository.findById(businessB)).isEmpty();
            assertThat(businessRepository.findAll())
                    .extracting(Business::getId)
                    .contains(businessA)
                    .doesNotContain(businessB);
            assertThat(appUserRepository.findById(tenantB.user().id())).isEmpty();
            assertThat(appUserRepository.findAll())
                    .extracting(user -> user.getId())
                    .doesNotContain(tenantB.user().id());
        } finally {
            TenantContext.clear();
        }

        TenantContext.set(tenantB.user().tenantId());
        try {
            assertThat(businessRepository.findById(businessB)).isPresent();
            assertThat(businessRepository.findById(businessA)).isEmpty();
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void meOnlyEverReturnsTheCallersOwnTenant() throws Exception {
        TokenResponse tenantA = register("Tenant A", uniqueEmail("me-a"));

        mockMvc.perform(get("/me").header(authorizationHeader(), bearer(tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenantA.user().id().toString()))
                .andExpect(jsonPath("$.tenantId").value(tenantA.user().tenantId().toString()))
                .andExpect(jsonPath("$.email").value(tenantA.user().email()));
    }

    private UUID insertBusiness(UUID tenantId, String name) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("insert into businesses (id, tenant_id, name) values (?, ?, ?)",
                id, tenantId, name);
        return id;
    }
}
