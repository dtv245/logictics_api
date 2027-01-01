package com.company.logicstic.ai.llm;

import java.util.List;

/** One external LLM service. Failures are {@link LlmProviderException}s and never carry the key. */
public interface LlmProviderApi {

    AiProvider provider();

    /** Asks for a JSON answer; the request names the model. */
    LlmClient.Response chat(LlmConnection connection, LlmClient.Request request);

    /** Models this key may use for generating text. Spends no tokens, so it also serves to check a key. */
    List<String> models(LlmConnection connection);
}
