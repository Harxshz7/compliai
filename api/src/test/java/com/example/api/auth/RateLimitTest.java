package com.example.api.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import com.example.api.support.IntegrationTestSupport;

@SpringBootTest(properties = {
        "app.rate-limit.auth.max-requests=3",
        "app.rate-limit.auth.window=PT1M"
})
@AutoConfigureMockMvc
class RateLimitTest extends IntegrationTestSupport {

    @Test
    void authEndpointsAreRateLimitedPerClientAddress() throws Exception {
        String limitedClient = "203.0.113.7";
        String otherClient = "203.0.113.8";

        for (int attempt = 0; attempt < 3; attempt++) {
            mockMvc.perform(loginAttempt(limitedClient))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(loginAttempt(limitedClient))
                .andExpect(status().isTooManyRequests());

        mockMvc.perform(loginAttempt(otherClient))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder loginAttempt(String clientIp)
            throws Exception {
        return post("/auth/login")
                .with(from(clientIp))
                .contentType(JSON)
                .content(json(Map.of("email", "nobody@example.test", "password", DEFAULT_PASSWORD)));
    }
}
