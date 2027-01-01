package com.company.logicstic.ai.provider;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.ai.llm.AiProvider;
import com.company.logicstic.ai.llm.GeminiApi;
import com.company.logicstic.ai.llm.LlmClient;
import com.company.logicstic.ai.llm.LlmProviderException;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.tenancy.TenantContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The provider settings from the API down to PostgreSQL 16; only the call to Google is replaced. */
@SpringBootTest(
        properties = {
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false",
            "app.ai.credentials-encryption-key=AAECAwQFBgcICQoLDA0ODw=="
        })
class AiProviderPostgresTest {

    private static final String TENANT = "tenant-ai";
    private static final String KEY = "made-up-gemini-key-9xQ2";
    private static final String ADMIN = "admin-ai@example.test";
    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("ai_provider_test");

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
    static void stop() {
        DATABASE.stop();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AiProviderService providers;

    @MockitoBean
    private GeminiApi gemini;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        jdbc.update("DELETE FROM ai_provider_settings");
        jdbc.update("""
                INSERT INTO employees(id,email,first_name,last_name,salary_type,status,joined_date,
                    salary_amount,salary_currency,employee_type,role_id)
                SELECT ?,?,'Văn A','Nguyễn','HOURLY','ACTIVE',now(),0,'VND','OFFICE_STAFF',null
                WHERE NOT EXISTS (SELECT 1 FROM employees WHERE email = ?)
                """, UUID.randomUUID(), ADMIN, ADMIN);
        when(gemini.provider()).thenReturn(AiProvider.GEMINI);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private ResultActions as(String role, MockHttpServletRequestBuilder request) throws Exception {
        TenantContext.setTenantId(TENANT);
        return mvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).with(user(ADMIN).roles(role)));
    }

    private ResultActions save(String body) throws Exception {
        return as("ADMIN", put("/api/ai/provider").content(body));
    }

    private void saveGemini() throws Exception {
        save("{\"choice\":\"Gemini\",\"apiKey\":\"" + KEY + "\"}").andExpect(status().isOk());
    }

    @Test
    void onlyAnAdminReachesTheProviderSettings() throws Exception {
        for (String role : List.of("DISPATCHER", "ACCOUNTANT", "DRIVER")) {
            as(role, get("/api/ai/provider")).andExpect(status().isForbidden());
            as(role, put("/api/ai/provider").content("{\"choice\":\"None\"}")).andExpect(status().isForbidden());
            as(role, post("/api/ai/provider/test").content("{\"provider\":\"Gemini\"}"))
                    .andExpect(status().isForbidden());
            as(role, delete("/api/ai/provider/keys/Gemini")).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/ai/provider")).andExpect(status().isUnauthorized());
    }

    @Test
    void savesAnEncryptedKeyAndNeverReturnsIt() throws Exception {
        as("ADMIN", get("/api/ai/provider"))
                .andExpect(jsonPath("$.data.choice").value("Server"))
                .andExpect(jsonPath("$.data.canStoreKeys").value(true))
                .andExpect(jsonPath("$.data.server.provider").value("None"));

        save("{\"choice\":\"Gemini\",\"apiKey\":\"" + KEY + "\"}")
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(KEY))))
                .andExpect(jsonPath("$.data.choice").value("Gemini"))
                .andExpect(jsonPath("$.data.providers[1].keyLast4").value("9xQ2"))
                .andExpect(jsonPath("$.data.providers[1].defaultModel").value("gemini-3.5-flash-lite"));

        String stored = jdbc.queryForObject("SELECT api_key_encrypted FROM ai_provider_settings", String.class);
        assertTrue(stored.startsWith("ENC:v1:"));
        assertFalse(stored.contains(KEY));
        as("ADMIN", get("/api/ai/provider")).andExpect(content().string(not(containsString("ENC:v1:"))));
        as("DISPATCHER", get("/api/ai/features"))
                .andExpect(jsonPath("$.data.llmProvider").value("Gemini"))
                .andExpect(jsonPath("$.data.activeModel").value("gemini-3.5-flash-lite"));
    }

    @Test
    void dispatchCallsTheChosenProviderWithTheSavedKeyAndModel() throws Exception {
        save("{\"choice\":\"Gemini\",\"model\":\"gemini-3.8-flash\",\"apiKey\":\"" + KEY + "\"}")
                .andExpect(status().isOk());

        var selection = providers.forTenant(TENANT).orElseThrow();
        selection.client().chat(new LlmClient.Request("s", "u", List.of(), 0.2, 10, selection.model()));

        assertEquals(AiProvider.GEMINI, selection.provider());
        assertEquals("gemini-3.8-flash", selection.model());
        verify(gemini).chat(argThat(connection -> KEY.equals(connection.apiKey())), any());
        assertTrue(providers.forTenant("another-company").isEmpty());
    }

    @Test
    void switchingKeepsTheSavedKeyAndOnlyOneProviderInUse() throws Exception {
        saveGemini();
        save("{\"choice\":\"Groq\",\"apiKey\":\"made-up-groq-key-00000000\"}")
                .andExpect(jsonPath("$.data.choice").value("Groq"));
        save("{\"choice\":\"None\"}").andExpect(jsonPath("$.data.choice").value("None"));
        assertTrue(providers.forTenant(TENANT).isEmpty());

        save("{\"choice\":\"Gemini\"}")
                .andExpect(jsonPath("$.data.choice").value("Gemini"))
                .andExpect(jsonPath("$.data.providers[1].keyLast4").value("9xQ2"));
        save("{\"choice\":\"Server\"}")
                .andExpect(jsonPath("$.data.choice").value("Server"))
                .andExpect(jsonPath("$.data.providers[0].keyLast4").value("0000"));
        assertEquals(
                0, jdbc.queryForObject("SELECT count(*) FROM ai_provider_settings WHERE is_active", Integer.class));
    }

    @Test
    void asksForAKeyAndLeavesTheFormerChoiceWhenNoneIsSaved() throws Exception {
        saveGemini();

        save("{\"choice\":\"Groq\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_API_KEY_REQUIRED"));

        as("ADMIN", get("/api/ai/provider")).andExpect(jsonPath("$.data.choice").value("Gemini"));
    }

    @Test
    void refusesUnknownChoicesAndMalformedInput() throws Exception {
        for (String body : List.of(
                "{}",
                "{\"choice\":\"Other\"}",
                "{\"choice\":\"Gemini\",\"apiKey\":\"short\"}",
                "{\"choice\":\"Gemini\",\"apiKey\":\"has a space in the middle\"}",
                "{\"choice\":\"Gemini\",\"model\":\"../../x\",\"apiKey\":\"" + KEY + "\"}")) {
            save(body).andExpect(status().isBadRequest()).andExpect(content().string(not(containsString(KEY))));
        }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM ai_provider_settings", Integer.class));
    }

    @Test
    void checksAKeyWithoutSavingIt() throws Exception {
        when(gemini.models(any()))
                .thenReturn(List.of("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-tts"));

        as("ADMIN", post("/api/ai/provider/test").content("{\"provider\":\"Gemini\",\"apiKey\":\"" + KEY + "\"}"))
                .andExpect(jsonPath("$.data.status").value("OK"))
                .andExpect(jsonPath("$.data.models.length()").value(2))
                .andExpect(jsonPath("$.data.models[0]").value("gemini-3.5-flash-lite"));
        as(
                        "ADMIN",
                        post("/api/ai/provider/test")
                                .content("{\"provider\":\"Gemini\",\"model\":\"gemini-0\",\"apiKey\":\"" + KEY + "\"}"))
                .andExpect(jsonPath("$.data.status").value("MODEL_NOT_FOUND"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM ai_provider_settings", Integer.class));
        as("ADMIN", post("/api/ai/provider/test").content("{\"provider\":\"Gemini\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_API_KEY_REQUIRED"));
    }

    @Test
    void tellsARejectedKeyFromAProviderThatIsDown() throws Exception {
        saveGemini();
        for (var reason : List.of(
                LlmProviderException.Reason.KEY_REJECTED,
                LlmProviderException.Reason.QUOTA_EXCEEDED,
                LlmProviderException.Reason.UNAVAILABLE)) {
            Mockito.reset(gemini);
            when(gemini.provider()).thenReturn(AiProvider.GEMINI);
            when(gemini.models(any())).thenThrow(new LlmProviderException(AiProvider.GEMINI, reason));
            as("ADMIN", post("/api/ai/provider/test").content("{\"provider\":\"Gemini\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value(reason.name()));
        }
    }

    @Test
    void removingTheKeyInUseGoesBackToTheServerSetting() throws Exception {
        saveGemini();

        as("ADMIN", delete("/api/ai/provider/keys/Gemini"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.choice").value("Server"))
                .andExpect(jsonPath("$.data.providers[1].keyLast4").doesNotExist());
        as("ADMIN", delete("/api/ai/provider/keys/Other")).andExpect(status().isNotFound());
    }

    @Test
    void asksToEnterTheKeyAgainWhenItCannotBeRead() {
        var former = new AiCredentialCipher("AAECAwQFBgcICQoLDA0ODw==").encrypt(KEY);
        var unreadable = assertThrows(
                ApiException.class, () -> new AiCredentialCipher("Dw4NDAsKCQgHBgUEAwIBAA==").decrypt(former));
        assertEquals("AI_API_KEY_UNREADABLE", unreadable.getCode());

        var missing = new AiCredentialCipher("");
        assertFalse(missing.isConfigured());
        assertEquals(
                "AI_KEY_STORAGE_NOT_CONFIGURED",
                assertThrows(ApiException.class, () -> missing.encrypt(KEY)).getCode());
    }

    @Test
    void theDatabaseRefusesTwoProvidersInUseAndAProviderWithoutAKey() throws Exception {
        saveGemini();
        String insert = """
                INSERT INTO ai_provider_settings(id,tenant_id,provider,is_active,updated_by_id,updated_at)
                VALUES (gen_random_uuid(),?,?,?,gen_random_uuid(),now())
                """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert, TENANT, "None", true));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert, TENANT, "Groq", false));
    }
}
