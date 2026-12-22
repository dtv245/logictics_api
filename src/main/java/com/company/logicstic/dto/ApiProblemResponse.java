package com.company.logicstic.dto;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Additive Problem Details fields carried alongside the established API error envelope.
 * The current implementation deliberately retains application/json instead of negotiating a problem media type.
 */
@io.swagger.v3.oas.annotations.media.Schema(
        name = "ApiProblemResponse",
        description = "Current application/json error envelope with additive Problem Details members.",
        requiredProperties = {
            "type",
            "title",
            "status",
            "detail",
            "instance",
            "success",
            "code",
            "message",
            "data",
            "errors",
            "meta",
            "params"
        })
public record ApiProblemResponse(
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Problem type URI; currently about:blank for all errors.",
                format = "uri",
                example = "about:blank")
        String type,

        @io.swagger.v3.oas.annotations.media.Schema(description = "Short HTTP reason phrase.", example = "Bad Request")
        String title,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "HTTP status returned by the server.",
                minimum = "400",
                maximum = "599",
                example = "400")
        int status,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Human-readable description of this occurrence.",
                example = "Request validation failed")
        String detail,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Request path that caused this problem; query parameters are omitted.",
                format = "uri-reference",
                example = "/api/pay-periods")
        String instance,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Legacy success flag; false for every error response.",
                allowableValues = "false",
                example = "false")
        boolean success,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Stable application-specific error identifier retained for existing clients.",
                example = "VALIDATION_FAILED")
        String code,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Legacy message field, retained with the same value as detail.",
                example = "Request validation failed")
        String message,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Legacy payload field; null for errors.",
                nullable = true)
        Object data,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Field-level validation or domain errors; empty when no field details apply.")
        List<ApiError> errors,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Legacy metadata including timestamp, request path, and request ID.")
        ResponseMeta meta,

        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Legacy error-specific parameters. Empty object when no additional parameters apply.",
                example = "{}")
        Map<String, Object> params) {
    public ApiProblemResponse {
        errors = errors == null ? List.of() : List.copyOf(errors);
        params = params == null ? null : Map.copyOf(params);
    }

    public static ApiProblemResponse failure(
            int status,
            String code,
            String message,
            List<ApiError> errors,
            Map<String, Object> params,
            HttpServletRequest request) {
        ApiResponse<Void> legacy = ApiResponse.failure(code, message, errors, params, request);
        HttpStatus httpStatus = HttpStatus.resolve(status);
        String title = httpStatus == null ? "HTTP Error" : httpStatus.getReasonPhrase();
        return new ApiProblemResponse(
                "about:blank",
                title,
                status,
                message,
                request.getRequestURI(),
                legacy.success(),
                legacy.code(),
                legacy.message(),
                legacy.data(),
                legacy.errors(),
                legacy.meta(),
                legacy.params());
    }
}
