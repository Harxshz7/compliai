package com.example.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.support.IntegrationTestSupport;

class AuthFlowTest extends IntegrationTestSupport {

    @Test
    void registerCreatesTenantAndOwnerAndIssuesTokens() throws Exception {
        String email = uniqueEmail("owner");
        TokenResponse tokens = register("Acme", email);

        assertThat(tokens.accessToken()).isNotBlank();
        assertThat(tokens.refreshToken()).isNotBlank();
        assertThat(tokens.tokenType()).isEqualTo("Bearer");
        assertThat(tokens.expiresIn()).isEqualTo(900);
        assertThat(tokens.user().roles()).containsExactly("BUSINESS_OWNER");
        assertThat(tokens.user().email()).isEqualTo(email);

        mockMvc.perform(get("/me").header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk());
    }

    @Test
    void loginReturnsTokensForAnExistingUser() throws Exception {
        String email = uniqueEmail("login");
        TokenResponse registered = register("Login Tenant", email);

        TokenResponse loggedIn = login(email, DEFAULT_PASSWORD);

        assertThat(loggedIn.user().id()).isEqualTo(registered.user().id());
        assertThat(loggedIn.refreshToken()).isNotEqualTo(registered.refreshToken());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        String email = uniqueEmail("wrong-password");
        register("Wrong Password Tenant", email);

        mockMvc.perform(post("/auth/login")
                        .contentType(JSON)
                        .content(json(Map.of("email", email, "password", "not-the-password"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        String email = uniqueEmail("duplicate");
        register("First Tenant", email);

        mockMvc.perform(post("/auth/register")
                        .contentType(JSON)
                        .content(json(Map.of(
                                "tenantName", "Second Tenant",
                                "fullName", "Someone Else",
                                "email", email,
                                "password", DEFAULT_PASSWORD))))
                .andExpect(status().isConflict());
    }

    @Test
    void refreshRotatesTheTokenAndReuseRevokesTheChain() throws Exception {
        TokenResponse initial = register("Rotation Tenant", uniqueEmail("rotate"));

        TokenResponse rotated = readTokens(mockMvc.perform(refreshRequest(initial.refreshToken()))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(rotated.refreshToken()).isNotEqualTo(initial.refreshToken());
        assertThat(rotated.accessToken()).isNotBlank();

        // Replaying the consumed token is treated as theft...
        mockMvc.perform(refreshRequest(initial.refreshToken()))
                .andExpect(status().isUnauthorized());
        // ...and revokes the rotated token as well.
        mockMvc.perform(refreshRequest(rotated.refreshToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        TokenResponse tokens = register("Logout Tenant", uniqueEmail("logout"));

        mockMvc.perform(post("/auth/logout")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(Map.of("refreshToken", tokens.refreshToken()))))
                .andExpect(status().isNoContent());

        mockMvc.perform(refreshRequest(tokens.refreshToken()))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder refreshRequest(String refreshToken) throws Exception {
        return post("/auth/refresh")
                .contentType(JSON)
                .content(json(Map.of("refreshToken", refreshToken)));
    }
}
