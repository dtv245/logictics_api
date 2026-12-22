package com.company.logicstic.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
        properties = {"spring.jpa.hibernate.ddl-auto=none", "spring.flyway.enabled=false", "app.tenancy.enabled=false"})
class OpenApiContractTest {
    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("openapi_contract_test");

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

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void generatedDocumentHasValidMetadataAndExplicitBearerDefaultsAndPublicOverrides() throws Exception {
        JsonNode document = document();

        assertEquals("LogisticsX API", document.path("info").path("title").asText());
        assertEquals("v1.0", document.path("info").path("version").asText());
        assertFalse(document.has("externalDocs"));
        assertFalse(document.path("info").has("contact"));
        assertFalse(document.path("info").has("license"));

        JsonNode schemes = document.path("components").path("securitySchemes");
        assertEquals("http", schemes.path("bearerAuth").path("type").asText());
        assertEquals("bearer", schemes.path("bearerAuth").path("scheme").asText());
        assertEquals("JWT", schemes.path("bearerAuth").path("bearerFormat").asText());
        assertTrue(document.path("security").get(0).has("bearerAuth"));

        assertEmptyOperationSecurity(document, "/api/health", "get");
        assertEmptyOperationSecurity(document, "/api/auth/lark/authorize", "get");
        assertEmptyOperationSecurity(document, "/api/auth/lark/callback", "post");
        assertEmptyOperationSecurity(document, "/api/payroll/provider-callbacks/{provider}", "post");
        assertEmptyOperationSecurity(document, "/api/lark/events", "post");

        JsonNode protectedOperation = document.path("paths")
                .path("/api/reports/profitability/by-load")
                .path("get");
        assertTrue(protectedOperation.path("responses").has("401"));
        assertTrue(protectedOperation.path("responses").has("403"));
    }

    @Test
    void generatedOperationsHaveUniqueIdsTagsSummariesAndSharedJsonErrorSchema() throws Exception {
        JsonNode document = document();
        JsonNode paths = document.path("paths");
        Set<String> operationIds = new HashSet<>();
        paths.properties()
                .forEach(path -> path.getValue().properties().forEach(method -> {
                    JsonNode operation = method.getValue();
                    String operationId = operation.path("operationId").asText();
                    assertFalse(operationId.isBlank(), path.getKey() + " " + method.getKey() + " has no operationId");
                    assertTrue(operationIds.add(operationId), "duplicate operationId: " + operationId);
                    assertFalse(
                            operation.path("summary").asText().isBlank(),
                            path.getKey() + " " + method.getKey() + " has no summary");
                    assertTrue(
                            operation.path("tags").isArray()
                                    && !operation.path("tags").isEmpty(),
                            path.getKey() + " " + method.getKey() + " has no tag");
                }));

        JsonNode operation = paths.path("/api/reports/profitability/by-load").path("get");
        JsonNode responses = operation.path("responses");
        for (String status : Set.of("400", "401", "403", "404", "409", "422", "500", "default")) {
            JsonNode content = responses.path(status).path("content");
            assertTrue(content.has("application/json"), status + " error must use application/json");
            assertEquals(
                    "#/components/schemas/ApiProblemResponse",
                    content.path("application/json").path("schema").path("$ref").asText());
            assertFalse(content.has("application/problem+json"));
        }

        JsonNode problem = document.path("components").path("schemas").path("ApiProblemResponse");
        JsonNode properties = problem.path("properties");
        for (String field : Set.of(
                "type",
                "title",
                "status",
                "detail",
                "instance",
                "success",
                "code",
                "message",
                "data",
                "errors",
                "meta",
                "params")) {
            assertTrue(properties.has(field), "missing Problem Details/legacy field " + field);
        }
        assertTrue(responses
                .path("400")
                .path("content")
                .path("application/json")
                .path("examples")
                .has("validationError"));
    }

    private JsonNode document() throws Exception {
        var response = mvc().perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        return JsonMapper.builder().build().readTree(response.getContentAsString());
    }

    private static void assertEmptyOperationSecurity(JsonNode document, String path, String method) {
        JsonNode security = document.path("paths").path(path).path(method).path("security");
        assertTrue(security.isArray(), path + " " + method + " must explicitly override global bearer auth");
        assertTrue(security.isEmpty(), path + " " + method + " must not require bearer auth");
    }
}
