package com.company.logicstic.ai.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.ai")
@Validated
public record AiProperties(
        boolean gapEnabled,
        boolean dispatchEnabled,
        boolean dryRun,
        @Positive int debounceSeconds,
        @Positive int cooldownMinutes,
        @Positive int maxAsks,
        /**
         * For companies that did not choose a provider: {@value #PROVIDER_NONE} (deterministic ranking only) or
         * {@value #PROVIDER_GROQ}.
         */
        @NotBlank String defaultProvider,
        /** Provider model; blank means the provider's own default. */
        String activeModel,
        String apiKey,
        String baseUrl,
        @Positive int maxTokens,
        @Positive int timeoutSeconds,
        @NotNull Map<String, TenantAiConfig> tenants) {
    public record TenantAiConfig(Boolean gapEnabled, Boolean dispatchEnabled, Boolean dryRun) {}

    public AiProperties(
            boolean gapEnabled,
            boolean dispatchEnabled,
            boolean dryRun,
            int debounceSeconds,
            int cooldownMinutes,
            int maxAsks,
            String defaultProvider,
            String activeModel,
            String apiKey,
            String baseUrl,
            int maxTokens,
            int timeoutSeconds) {
        this(
                gapEnabled,
                dispatchEnabled,
                dryRun,
                debounceSeconds,
                cooldownMinutes,
                maxAsks,
                defaultProvider,
                activeModel,
                apiKey,
                baseUrl,
                maxTokens,
                timeoutSeconds,
                Map.of());
    }

    @ConstructorBinding
    public AiProperties {
        debounceSeconds = debounceSeconds <= 0 ? 30 : debounceSeconds;
        cooldownMinutes = cooldownMinutes <= 0 ? 5 : cooldownMinutes;
        maxAsks = maxAsks <= 0 ? 3 : maxAsks;
        defaultProvider =
                (defaultProvider == null || defaultProvider.isBlank()) ? PROVIDER_NONE : defaultProvider.trim();
        activeModel = activeModel == null ? "" : activeModel.trim();
        apiKey = apiKey == null ? "" : apiKey;
        baseUrl = baseUrl == null ? "" : baseUrl;
        maxTokens = maxTokens <= 0 ? 4096 : maxTokens;
        timeoutSeconds = timeoutSeconds <= 0 ? 15 : timeoutSeconds;
        tenants = tenants == null ? Map.of() : Map.copyOf(tenants);
    }

    public static AiProperties defaults() {
        return new AiProperties(false, false, false, 30, 5, 3, PROVIDER_NONE, "", "", "", 4096, 15, Map.of());
    }

    public static final String PROVIDER_NONE = "None";
    public static final String PROVIDER_GROQ = "Groq";

    /** Whether the server itself offers an LLM to rerank verified candidates; only Groq can be set up that way. */
    public boolean llmRerankEnabled() {
        return PROVIDER_GROQ.equalsIgnoreCase(defaultProvider);
    }

    public boolean isGapEnabledFor(String tenantId) {
        if (tenants != null && tenantId != null && tenants.containsKey(tenantId)) {
            Boolean val = tenants.get(tenantId).gapEnabled();
            if (val != null) {
                return val;
            }
        }
        return gapEnabled;
    }

    public boolean isDispatchEnabledFor(String tenantId) {
        if (tenants != null && tenantId != null && tenants.containsKey(tenantId)) {
            Boolean val = tenants.get(tenantId).dispatchEnabled();
            if (val != null) {
                return val;
            }
        }
        return dispatchEnabled;
    }

    public boolean isDryRunFor(String tenantId) {
        if (tenants != null && tenantId != null && tenants.containsKey(tenantId)) {
            Boolean val = tenants.get(tenantId).dryRun();
            if (val != null) {
                return val;
            }
        }
        return dryRun;
    }

    @Override
    public String toString() {
        return "AiProperties[gapEnabled=" + gapEnabled + ", dispatchEnabled=" + dispatchEnabled + ", dryRun=" + dryRun
                + ", provider=" + defaultProvider + ", model=" + activeModel + ", apiKey=<redacted>]";
    }
}
