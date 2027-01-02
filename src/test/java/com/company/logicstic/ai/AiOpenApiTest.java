package com.company.logicstic.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=none", "spring.flyway.enabled=false"})
class AiOpenApiTest {
    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("ai_openapi_test");

    static {
        DATABASE.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @Test
    @DisplayName("OpenAPI v3 api-docs generates and exposes all AI Gap and AI Dispatch endpoints")
    void openApiIncludesAllAiEndpoints() throws Exception {
        var response = MockMvcBuilders.webAppContextSetup(context)
                .build()
                .perform(get("/v3/api-docs"))
                .andReturn()
                .getResponse();

        assertEquals(200, response.getStatus());

        var json = JsonMapper.builder().build();
        var document = json.readTree(response.getContentAsString());
        var paths = document.path("paths");

        // Verify required AI endpoints from contract
        assertTrue(paths.has("/api/ai/features"), "Missing /api/ai/features");
        assertTrue(paths.has("/api/ai/loads/{loadId}/status"), "Missing /api/ai/loads/{loadId}/status");
        assertTrue(paths.has("/api/ai/loads/overview"), "Missing /api/ai/loads/overview");
        assertTrue(paths.has("/api/ai/loads/{loadId}/rerun"), "Missing /api/ai/loads/{loadId}/rerun");
        assertTrue(paths.has("/api/ai/runs"), "Missing /api/ai/runs");

        assertTrue(paths.has("/api/ai/gaps"), "Missing /api/ai/gaps");
        assertTrue(paths.has("/api/ai/gaps/check"), "Missing /api/ai/gaps/check");
        assertTrue(paths.has("/api/ai/gaps/{id}/dismiss"), "Missing /api/ai/gaps/{id}/dismiss");
        assertTrue(paths.has("/api/ai/gaps/{id}/answer"), "Missing /api/ai/gaps/{id}/answer");

        assertTrue(paths.has("/api/ai/dispatch/runs"), "Missing /api/ai/dispatch/runs");
        assertTrue(paths.has("/api/ai/dispatch/sessions"), "Missing /api/ai/dispatch/sessions");
        assertTrue(paths.has("/api/ai/dispatch/sessions/{id}"), "Missing /api/ai/dispatch/sessions/{id}");
        assertTrue(paths.has("/api/ai/dispatch/pending"), "Missing /api/ai/dispatch/pending");
        assertTrue(
                paths.has("/api/ai/dispatch/decisions/{id}/approve"),
                "Missing /api/ai/dispatch/decisions/{id}/approve");
        assertTrue(
                paths.has("/api/ai/dispatch/decisions/{id}/reject"), "Missing /api/ai/dispatch/decisions/{id}/reject");
        assertTrue(paths.has("/api/ai/dispatch/sessions/{id}/cancel"), "Missing /api/ai/dispatch/sessions/{id}/cancel");
        assertTrue(paths.has("/api/ai/config"), "Missing /api/ai/config");
        assertTrue(paths.has("/api/ai/provider"), "Missing /api/ai/provider");
        assertTrue(paths.has("/api/ai/provider/test"), "Missing /api/ai/provider/test");
        assertTrue(paths.has("/api/ai/provider/keys/{provider}"), "Missing /api/ai/provider/keys/{provider}");
    }
}
