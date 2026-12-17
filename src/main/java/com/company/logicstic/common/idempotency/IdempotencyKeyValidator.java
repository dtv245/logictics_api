package com.company.logicstic.common.idempotency;

import com.company.logicstic.dto.ApiError;
import com.company.logicstic.exception.ApiException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/** Validates the optional Idempotency-Key header without changing key contents. */
public final class IdempotencyKeyValidator {
    public static final String HEADER_NAME = "Idempotency-Key";
    public static final String INVALID_KEY_CODE = "IDEMPOTENCY_KEY_INVALID";

    private static final Pattern VALID_KEY = Pattern.compile("[A-Za-z0-9_-]{8,128}");
    private static final String INVALID_KEY_MESSAGE =
            "Idempotency-Key must contain 8 to 128 ASCII letters, digits, underscores, or hyphens";

    private IdempotencyKeyValidator() {}

    /** Returns empty when the optional header is absent; validates but never trims or rewrites it. */
    public static Optional<String> validateOptional(String key) {
        if (key == null) {
            return Optional.empty();
        }
        if (!VALID_KEY.matcher(key).matches()) {
            throw invalidKey();
        }
        return Optional.of(key);
    }

    static String validateRequired(String key) {
        return validateOptional(key).orElseThrow(IdempotencyKeyValidator::invalidKey);
    }

    private static ApiException invalidKey() {
        return new ApiException(
                HttpStatus.BAD_REQUEST,
                INVALID_KEY_CODE,
                INVALID_KEY_MESSAGE,
                List.of(new ApiError(HEADER_NAME, INVALID_KEY_CODE, INVALID_KEY_MESSAGE)),
                Map.<String, Object>of("minLength", 8, "maxLength", 128, "allowedCharacters", "A-Z, a-z, 0-9, _ and -"));
    }
}
