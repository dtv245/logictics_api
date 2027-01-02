package com.company.logicstic.ai.llm;

import com.company.logicstic.ai.llm.LlmProviderException.Reason;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Groq, through its OpenAI-compatible API. */
@Component
@RequiredArgsConstructor
public class GroqApi implements LlmProviderApi {

    private static final String BASE_URL = "https://api.groq.com/openai/v1";

    private final LlmHttp http;

    @Override
    public AiProvider provider() {
        return AiProvider.GROQ;
    }

    @Override
    public LlmClient.Response chat(LlmConnection connection, LlmClient.Request request) {
        Map<String, Object> body = Map.of(
                "model", request.model(),
                "messages",
                        List.of(
                                Map.of("role", "system", "content", request.systemPrompt()),
                                Map.of("role", "user", "content", request.userPrompt())),
                "temperature", request.temperature(),
                "max_tokens", request.maxTokens(),
                "response_format", Map.of("type", "json_object"));
        JsonNode response =
                http.post(provider(), uri(connection, "/chat/completions"), "Authorization", bearer(connection), body);
        String content =
                response.path("choices").path(0).path("message").path("content").asString("");
        if (content.isBlank()) {
            throw new LlmProviderException(provider(), Reason.EMPTY_RESPONSE);
        }
        JsonNode usage = response.path("usage");
        return new LlmClient.Response(
                content,
                List.of(),
                usage.path("prompt_tokens").asInt(0),
                usage.path("completion_tokens").asInt(0),
                response.path("model").asString(request.model()));
    }

    @Override
    public List<String> models(LlmConnection connection) {
        JsonNode response = http.get(provider(), uri(connection, "/models"), "Authorization", bearer(connection));
        List<String> models = new ArrayList<>();
        for (JsonNode model : response.path("data")) {
            models.add(model.path("id").asString(""));
        }
        return models;
    }

    private static URI uri(LlmConnection connection, String path) {
        return URI.create(connection.urlOr(BASE_URL) + path);
    }

    private static String bearer(LlmConnection connection) {
        return "Bearer " + connection.apiKey();
    }
}
