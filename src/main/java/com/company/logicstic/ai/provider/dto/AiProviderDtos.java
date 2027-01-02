package com.company.logicstic.ai.provider.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class AiProviderDtos {

    private static final String MODEL = "[A-Za-z0-9][A-Za-z0-9._-]*(/[A-Za-z0-9][A-Za-z0-9._-]*)*";
    private static final String MODEL_MESSAGE = "Tên mô hình chỉ gồm chữ, số, dấu chấm, gạch nối và gạch chéo";
    private static final String KEY_MESSAGE = "Khóa API không được có khoảng trắng";

    private AiProviderDtos() {}

    /**
     * @param choice what the company chose: {@code Server}, {@code None}, {@code Groq} or {@code Gemini}
     * @param canStoreKeys false when the server has no encryption key, so a key cannot be saved
     */
    public record SettingsView(String choice, boolean canStoreKeys, ServerView server, List<ProviderView> providers) {}

    /** What {@code Server} means right now; the provider is {@code None} when the server has none. */
    public record ServerView(String provider, String model) {}

    /** A provider the company can choose. The key itself is never returned, only its last characters. */
    public record ProviderView(
            String provider, String defaultModel, String model, String keyLast4, OffsetDateTime updatedAt) {}

    /** A blank model means the provider's default; a missing key keeps the one already saved. */
    public record SaveRequest(
            @NotBlank @Pattern(regexp = "Server|None|Groq|Gemini", message = "Lựa chọn AI không hợp lệ")
            String choice,

            @Size(max = 100) @Pattern(regexp = MODEL, message = MODEL_MESSAGE)
            String model,

            @Size(min = 20, max = 500) @Pattern(regexp = "\\S+", message = KEY_MESSAGE)
            String apiKey) {

        @Override
        public String toString() {
            return "SaveRequest[choice=" + choice + ", model=" + model + ", apiKey=<redacted>]";
        }
    }

    /** A missing key checks the one already saved. */
    public record TestRequest(
            @NotBlank @Pattern(regexp = "Groq|Gemini", message = "Lựa chọn AI không hợp lệ")
            String provider,

            @Size(max = 100) @Pattern(regexp = MODEL, message = MODEL_MESSAGE)
            String model,

            @Size(min = 20, max = 500) @Pattern(regexp = "\\S+", message = KEY_MESSAGE)
            String apiKey) {

        @Override
        public String toString() {
            return "TestRequest[provider=" + provider + ", model=" + model + ", apiKey=<redacted>]";
        }
    }

    /**
     * @param status {@code OK}, {@code MODEL_NOT_FOUND}, {@code KEY_REJECTED}, {@code QUOTA_EXCEEDED},
     *     {@code REQUEST_REJECTED} or {@code UNAVAILABLE}
     * @param models text models the key can use, to choose from
     */
    public record TestResult(String status, List<String> models) {}
}
