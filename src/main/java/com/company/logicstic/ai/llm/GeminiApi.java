package com.company.logicstic.ai.llm;

import com.company.logicstic.ai.llm.LlmProviderException.Reason;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

/** Google Gemini, through the {@code generateContent} REST API. */
@Component
@RequiredArgsConstructor
public class GeminiApi implements LlmProviderApi {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final String KEY_HEADER = "x-goog-api-key";
    private static final String GENERATE = "generateContent";

    private final LlmHttp http;

    @Override
    public AiProvider provider() {
        return AiProvider.GEMINI;
    }

    @Override
    public LlmClient.Response chat(LlmConnection connection, LlmClient.Request request) {
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", request.systemPrompt()))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", request.userPrompt())))),
                "generationConfig",
                        Map.of(
                                "temperature", request.temperature(),
                                "maxOutputTokens", request.maxTokens(),
                                "responseMimeType", "application/json"));
        URI uri = UriComponentsBuilder.fromUriString(connection.urlOr(BASE_URL) + "/models/{model}:" + GENERATE)
                .encode()
                .buildAndExpand(request.model())
                .toUri();
        JsonNode response = http.post(provider(), uri, KEY_HEADER, connection.apiKey(), body);
        String content = answerOf(response.path("candidates").path(0));
        if (content.isBlank()) {
            throw new LlmProviderException(provider(), Reason.EMPTY_RESPONSE);
        }
        JsonNode usage = response.path("usageMetadata");
        return new LlmClient.Response(
                content,
                List.of(),
                usage.path("promptTokenCount").asInt(0),
                // Thinking is billed as output, so it is counted there.
                usage.path("candidatesTokenCount").asInt(0)
                        + usage.path("thoughtsTokenCount").asInt(0),
                response.path("modelVersion").asString(request.model()));
    }

    @Override
    public List<String> models(LlmConnection connection) {
        URI uri = URI.create(connection.urlOr(BASE_URL) + "/models?pageSize=1000");
        JsonNode response = http.get(provider(), uri, KEY_HEADER, connection.apiKey());
        List<String> models = new ArrayList<>();
        for (JsonNode model : response.path("models")) {
            for (JsonNode method : model.path("supportedGenerationMethods")) {
                if (GENERATE.equals(method.asString(""))) {
                    models.add(model.path("name").asString("").replaceFirst("^models/", ""));
                }
            }
        }
        return models;
    }

    private static String answerOf(JsonNode candidate) {
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asString(""));
            }
        }
        return text.toString();
    }
}
