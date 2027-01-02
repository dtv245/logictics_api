package com.company.logicstic.ai.llm;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** An external LLM service the app can call, and the labels its dispatch runs are stored under. */
@Getter
@RequiredArgsConstructor
public enum AiProvider {
    GROQ("Groq", "openai/gpt-oss-20b"),
    GEMINI("Gemini", "gemini-3.5-flash-lite");

    /** Name used in the API, the settings table and messages. */
    private final String label;

    /** Used when no model was chosen. */
    private final String defaultModel;

    public static Optional<AiProvider> ofLabel(String label) {
        return Arrays.stream(values())
                .filter(provider -> provider.label.equalsIgnoreCase(label))
                .findFirst();
    }

    /** The provider that produced a run, from the ranking source stored with it. */
    public static Optional<AiProvider> ofRankingSource(String rankingSource) {
        return Arrays.stream(values())
                .filter(provider -> rankingSource != null
                        && rankingSource.toLowerCase(Locale.ROOT).startsWith(provider.prefix()))
                .findFirst();
    }

    public String rankingSource() {
        return prefix() + "llm_evidence_rerank_v1";
    }

    public String toolName() {
        return prefix() + "dispatch_rerank_v1";
    }

    public String resultCode() {
        return name() + "_RERANKED";
    }

    private String prefix() {
        return name().toLowerCase(Locale.ROOT) + "_";
    }
}
