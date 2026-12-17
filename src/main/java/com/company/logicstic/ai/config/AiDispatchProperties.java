package com.company.logicstic.ai.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration boundary for the v1 dispatcher; absent operational limits stay unset. */
@ConfigurationProperties(prefix = "ai.dispatch")
@Validated
public record AiDispatchProperties(
        boolean autoEnabled,
        /** Explicit opt-in before an AI suggestion may be executed. Defaults to off. */
        boolean approvalEnabled,
        @Positive Integer maxSteps,
        @Positive Integer maxToolCalls,
        @Positive Integer maxToolOutputChars,
        Duration sessionTimeout,
        Duration decisionTtl,
        Duration llmTimeout,
        @Positive Integer maxTokens,
        @DecimalMin("0.0") @DecimalMax("2.0") BigDecimal temperature,
        String defaultProvider,
        @NotNull List<String> fallbackOrder,
        @NotNull Map<String, @Valid ProviderProperties> providers,
        @NotNull Map<String, Object> pricing) {

    public AiDispatchProperties {
        fallbackOrder = fallbackOrder == null ? List.of() : List.copyOf(fallbackOrder);
        providers = providers == null ? Map.of() : Map.copyOf(providers);
        pricing = pricing == null ? Map.of() : Map.copyOf(pricing);
    }

    public record ProviderProperties(String type, String baseUrl, String apiKey, String model) {
        @Override
        public String toString() {
            return "ProviderProperties[type=" + type + ", baseUrl=<redacted>"
                    + ", apiKey=<redacted>, model=" + model + "]";
        }
    }

    @Override
    public String toString() {
        return "AiDispatchProperties[autoEnabled=" + autoEnabled + ", approvalEnabled=" + approvalEnabled
                + ", maxSteps=" + maxSteps
                + ", maxToolCalls=" + maxToolCalls + ", maxToolOutputChars=" + maxToolOutputChars
                + ", sessionTimeout=" + sessionTimeout + ", decisionTtl=" + decisionTtl
                + ", llmTimeout=" + llmTimeout + ", maxTokens=" + maxTokens
                + ", temperature=" + temperature + ", defaultProvider=" + defaultProvider
                + ", fallbackOrder=" + fallbackOrder + ", configuredProviders=" + providers.keySet()
                + ", providerCredentials=<redacted>, pricing=<redacted>]";
    }
}
