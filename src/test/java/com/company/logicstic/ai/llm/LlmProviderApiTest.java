package com.company.logicstic.ai.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.llm.LlmProviderException.Reason;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The two provider clients against a local stand-in, so the sent and read fields are checked over HTTP. */
class LlmProviderApiTest {

    private static final String KEY = "a-made-up-key-for-tests";
    private static final LlmClient.Request REQUEST =
            new LlmClient.Request("hệ thống", "ứng viên", List.of(), 0.2, 512, "model-x");

    private final LlmHttp http = new LlmHttp(AiProperties.defaults());
    private final GroqApi groq = new GroqApi(http);
    private final GeminiApi gemini = new GeminiApi(http);

    private HttpServer server;
    private int status = 200;
    private String answer = "{}";
    private String path;
    private String authorization;
    private String googleKey;
    private JsonNode sent;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            path = exchange.getRequestURI().toString();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            googleKey = exchange.getRequestHeaders().getFirst("x-goog-api-key");
            byte[] body = exchange.getRequestBody().readAllBytes();
            sent = body.length == 0 ? null : JsonMapper.builder().build().readTree(body);
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private LlmConnection connection() {
        return new LlmConnection(KEY, "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/");
    }

    @Test
    void geminiSendsTheDocumentedFieldsAndSkipsThoughts() {
        answer = """
                {"candidates":[{"content":{"parts":[{"text":"nghĩ","thought":true},{"text":"{\\"a\\":"},{"text":"1}"}]}}],
                 "usageMetadata":{"promptTokenCount":90,"candidatesTokenCount":40,"thoughtsTokenCount":5},
                 "modelVersion":"model-x-001"}""";

        var response = gemini.chat(connection(), REQUEST);

        assertEquals("/v1/models/model-x:generateContent", path);
        assertEquals(KEY, googleKey);
        assertNull(authorization);
        assertEquals("hệ thống", sent.at("/systemInstruction/parts/0/text").asString());
        assertEquals("user", sent.at("/contents/0/role").asString());
        assertEquals("ứng viên", sent.at("/contents/0/parts/0/text").asString());
        assertEquals(512, sent.at("/generationConfig/maxOutputTokens").asInt());
        assertEquals(
                "application/json",
                sent.at("/generationConfig/responseMimeType").asString());
        assertEquals("{\"a\":1}", response.text());
        assertEquals(90, response.inputTokens());
        assertEquals(45, response.outputTokens());
        assertEquals("model-x-001", response.model());
    }

    @Test
    void groqSendsTheOpenAiFields() {
        answer = """
                {"choices":[{"message":{"content":"{}"}}],
                 "usage":{"prompt_tokens":7,"completion_tokens":3},"model":"model-x"}""";

        var response = groq.chat(connection(), REQUEST);

        assertEquals("/v1/chat/completions", path);
        assertEquals("Bearer " + KEY, authorization);
        assertEquals("model-x", sent.path("model").asString());
        assertEquals("json_object", sent.at("/response_format/type").asString());
        assertEquals("{}", response.text());
        assertEquals(7, response.inputTokens());
        assertEquals(3, response.outputTokens());
    }

    @Test
    void listsOnlyModelsThatGenerateContent() {
        answer = """
                {"models":[{"name":"models/gemini-a","supportedGenerationMethods":["generateContent","countTokens"]},
                 {"name":"models/embedding-b","supportedGenerationMethods":["embedContent"]}]}""";
        assertEquals(List.of("gemini-a"), gemini.models(connection()));

        answer = "{\"data\":[{\"id\":\"openai/gpt-oss-20b\"}]}";
        assertEquals(List.of("openai/gpt-oss-20b"), groq.models(connection()));
        assertEquals("/v1/models", path);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "400 | {\"error\":{\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}} | KEY_REJECTED",
                "400 | {\"error\":{\"message\":\"bad field\"}} | REQUEST_REJECTED",
                "401 | {} | KEY_REJECTED",
                "403 | {} | KEY_REJECTED",
                "404 | {} | REQUEST_REJECTED",
                "429 | {} | QUOTA_EXCEEDED",
                "503 | {} | UNAVAILABLE"
            })
    void namesWhyTheProviderRefused(int code, String body, Reason expected) {
        status = code;
        answer = body;

        for (LlmProviderApi api : List.of(groq, gemini)) {
            var asked = assertThrows(LlmProviderException.class, () -> api.chat(connection(), REQUEST));
            var listed = assertThrows(LlmProviderException.class, () -> api.models(connection()));
            assertEquals(expected, asked.getReason());
            assertEquals(expected, listed.getReason());
            assertFalse(asked.getMessage().contains(KEY));
        }
    }

    @Test
    void reportsAnEmptyAnswerAndAServiceThatIsDown() {
        for (LlmProviderApi api : List.of(groq, gemini)) {
            var empty = assertThrows(LlmProviderException.class, () -> api.chat(connection(), REQUEST));
            assertEquals(Reason.EMPTY_RESPONSE, empty.getReason());
        }
        server.stop(0);
        var down = assertThrows(LlmProviderException.class, () -> gemini.models(connection()));
        assertEquals(Reason.UNAVAILABLE, down.getReason());
        assertEquals("GEMINI_PROVIDER_UNAVAILABLE", down.getCode());
    }

    @Test
    void theKeyStaysOutOfLogs() {
        assertFalse(connection().toString().contains(KEY));
    }
}
