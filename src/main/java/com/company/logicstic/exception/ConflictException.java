package com.company.logicstic.exception;

import com.company.logicstic.dto.ApiError;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Exception for conflict scenarios (duplicate resources, state conflicts).
 */
public class ConflictException extends ApiException {

    /**
     * @deprecated Use {@link #forUniqueField(String, String)} for duplicate input
     * values, or the code/message constructor for command conflicts.
     */
    @Deprecated
    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }

    public ConflictException(String message, List<ApiError> errors) {
        super(HttpStatus.CONFLICT, "DUPLICATE_VALUE", message, errors, Map.of());
    }

    public static ConflictException forUniqueField(String field, String userMessage) {
        return new ConflictException(
                userMessage, List.of(new ApiError(field, "UNIQUE", "This value is already in use")));
    }

    public ConflictException(String code, String message, List<ApiError> errors) {
        super(HttpStatus.CONFLICT, code, message, errors, Map.of());
    }

    public ConflictException(String code, String message, List<ApiError> errors, Map<String, Object> params) {
        super(HttpStatus.CONFLICT, code, message, errors, params);
    }
}
