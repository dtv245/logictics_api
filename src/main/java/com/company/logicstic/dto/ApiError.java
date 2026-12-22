package com.company.logicstic.dto;

@io.swagger.v3.oas.annotations.media.Schema(
        name = "ApiError",
        description = "A field-level validation or domain error.")
public record ApiError(
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Request field or parameter associated with the error; null for non-field errors.",
                nullable = true,
                example = "periodCode")
        String field,

        @io.swagger.v3.oas.annotations.media.Schema(description = "Stable error identifier.", example = "NotBlank")
        String code,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Safe, consumer-facing error message.",
                example = "must not be blank")
        String message,

        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY)
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Constraint parameters or safe details; omitted when empty.")
        java.util.Map<String, Object> params) {
    public ApiError {
        params = params == null ? java.util.Map.of() : java.util.Map.copyOf(params);
    }

    public ApiError(String field, String code, String message) {
        this(field, code, message, java.util.Map.of());
    }
}
