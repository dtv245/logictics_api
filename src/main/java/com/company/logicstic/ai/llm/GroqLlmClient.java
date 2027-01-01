package com.company.logicstic.ai.llm;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Groq with the server's own key ({@code AI_LLM_*}), for companies that did not choose a provider. */
@Component
@Profile("groq-dispatch-test")
@RequiredArgsConstructor
public class GroqLlmClient implements LlmClient {

    private final AiProperties properties;
    private final GroqApi groq;

    @Override
    public Response chat(Request request) {
        if (properties.apiKey().isBlank()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "GROQ_API_KEY_MISSING",
                    "Thiếu AI_LLM_API_KEY cho profile groq-dispatch-test.");
        }
        return groq.chat(new LlmConnection(properties.apiKey(), properties.baseUrl()), request);
    }
}
