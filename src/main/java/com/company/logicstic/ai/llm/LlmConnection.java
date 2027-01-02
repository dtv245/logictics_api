package com.company.logicstic.ai.llm;

/** Where and with which key to reach a provider. A blank base URL means the provider's public address. */
public record LlmConnection(String apiKey, String baseUrl) {

    public static LlmConnection of(String apiKey) {
        return new LlmConnection(apiKey, "");
    }

    String urlOr(String defaultBaseUrl) {
        String url = baseUrl == null || baseUrl.isBlank() ? defaultBaseUrl : baseUrl.trim();
        return url.replaceAll("/+$", "");
    }

    @Override
    public String toString() {
        return "LlmConnection[apiKey=<redacted>, baseUrl=" + baseUrl + "]";
    }
}
