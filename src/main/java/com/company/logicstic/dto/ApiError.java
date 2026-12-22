package com.company.logicstic.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(name = "ApiError", description = "A field-level validation or domain error.")
public record ApiError(
        @Schema(
                description = "Request field or parameter associated with the error; null for non-field errors.",
                nullable = true,
                example = "periodCode")
        String field,

        @Schema(description = "Stable error identifier.", example = "NotBlank")
        String code,

        @Schema(description = "Safe, consumer-facing error message.", example = "must not be blank")
        String message,

        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        @Schema(description = "Constraint parameters or safe details; omitted when empty.")
        Map<String, Object> params) {
    public ApiError {
        params = params == null ? Map.of() : Map.copyOf(params);
    }

    public ApiError(String field, String code, String message) {
        this(field, code, message, Map.of());
    }
}
