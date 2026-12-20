package com.example.api.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.api.auth.dto.TokenResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Boots the API against a real PostgreSQL. Testcontainers is used when a Docker
 * daemon is reachable; otherwise an embedded PostgreSQL is started so the same
 * assertions can run on machines without Docker.
 */
@SpringBootTest(properties = "app.rate-limit.auth.max-requests=1000")
@AutoConfigureMockMvc
public abstract class IntegrationTestSupport {

    protected static final String DEFAULT_PASSWORD = "Password123!";
    protected static final MediaType JSON = MediaType.APPLICATION_JSON;

    private static final PostgreSQLContainer<?> POSTGRES;
    private static final EmbeddedPostgres EMBEDDED;
    private static final FakeS3Server FAKE_S3;

    static {
        FakeS3Server s3;
        try {
            s3 = new FakeS3Server();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not start the fake S3 server", ex);
        }
        FAKE_S3 = s3;
        Runtime.getRuntime().addShutdownHook(new Thread(s3::stop));

        PostgreSQLContainer<?> container = null;
        EmbeddedPostgres embedded = null;

        if (dockerAvailable()) {
            container = new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("app")
                    .withUsername("postgres")
                    .withPassword("postgres");
            container.start();
            PostgreSQLContainer<?> started = container;
            Runtime.getRuntime().addShutdownHook(new Thread(started::stop));
            System.out.println("[tests] PostgreSQL via Testcontainers");
        } else {
            try {
                embedded = EmbeddedPostgres.builder().start();
            } catch (IOException ex) {
                throw new IllegalStateException("Neither Docker nor embedded PostgreSQL is available", ex);
            }
            EmbeddedPostgres started = embedded;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    started.close();
                } catch (Exception ignored) {
                    // shutting down
                }
            }));
            System.out.println("[tests] Docker unavailable: PostgreSQL via embedded-postgres");
        }
        POSTGRES = container;
        EMBEDDED = embedded;
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES != null
                ? POSTGRES.getJdbcUrl()
                : EMBEDDED.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username",
                () -> POSTGRES != null ? POSTGRES.getUsername() : "postgres");
        registry.add("spring.datasource.password",
                () -> POSTGRES != null ? POSTGRES.getPassword() : "postgres");
        registry.add("app.s3.endpoint", FAKE_S3::endpoint);
        registry.add("app.s3.region", () -> "us-east-1");
        registry.add("app.s3.bucket", () -> "test-uploads");
        registry.add("app.s3.access-key", () -> "test-access");
        registry.add("app.s3.secret-key", () -> "test-secret");
        registry.add("app.s3.presign-ttl", () -> "PT5M");
        // Redis is mocked or unused in these tests; the worker is driven directly.
        registry.add("app.extraction.worker-enabled", () -> "false");
    }

    protected static FakeS3Server fakeS3() {
        return FAKE_S3;
    }

    private static boolean dockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    protected TokenResponse register(String tenantName, String email) throws Exception {
        return register(tenantName, email, DEFAULT_PASSWORD);
    }

    protected TokenResponse register(String tenantName, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/register")
                        .contentType(JSON)
                        .content(json(Map.of(
                                "tenantName", tenantName,
                                "fullName", "Owner of " + tenantName,
                                "email", email,
                                "password", password))))
                .andExpect(status().isCreated())
                .andReturn();
        return readTokens(result);
    }

    protected TokenResponse login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return readTokens(result);
    }

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected TokenResponse readTokens(MvcResult result) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(), TokenResponse.class);
    }

    protected static String bearer(TokenResponse tokens) {
        return "Bearer " + tokens.accessToken();
    }

    protected static RequestPostProcessor from(String clientIp) {
        return request -> {
            request.setRemoteAddr(clientIp);
            return request;
        };
    }

    protected static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    protected static String authorizationHeader() {
        return HttpHeaders.AUTHORIZATION;
    }
}
