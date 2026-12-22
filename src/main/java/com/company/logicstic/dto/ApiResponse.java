package com.company.logicstic.dto;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.data.domain.Page;

@io.swagger.v3.oas.annotations.media.Schema(
        description =
                "Stable JSON envelope for successful operations. Paginated list items remain in data; pagination is in meta.pagination.")
public record ApiResponse<T>(
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "True when the request completed successfully.",
                example = "true")
        boolean success,

        @io.swagger.v3.oas.annotations.media.Schema(description = "Stable application response code.", example = "OK")
        String code,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Human-readable response message.",
                example = "Request completed successfully")
        String message,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Resource, resource list, or command result returned by the operation.")
        T data,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Empty for successful responses; field-level details are used for errors.")
        List<ApiError> errors,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Timestamp, request path, request ID and optional pagination metadata.")
        ResponseMeta meta,

        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Optional extension parameters; omitted for successful responses.",
                nullable = true)
        java.util.Map<String, Object> params) {
    public ApiResponse {
        errors = errors == null ? List.of() : List.copyOf(errors);
        params = params == null ? null : java.util.Map.copyOf(params);
    }

    public ApiResponse(boolean success, String code, String message, T data, List<ApiError> errors, ResponseMeta meta) {
        this(success, code, message, data, errors, meta, success ? null : java.util.Map.of());
    }

    public static <T> ApiResponse<T> success(T data, HttpServletRequest request) {
        return success("OK", "Request completed successfully", data, request);
    }

    public static <T> ApiResponse<T> success(String code, String message, T data, HttpServletRequest request) {
        return new ApiResponse<>(true, code, message, data, List.of(), ResponseMeta.from(request));
    }

    /** Keeps the established list-in-data shape and adds page metadata under meta.pagination. */
    public static <T> ApiResponse<List<T>> successPage(Page<T> page, HttpServletRequest request) {
        return new ApiResponse<>(
                true,
                "OK",
                "Request completed successfully",
                page.getContent(),
                List.of(),
                ResponseMeta.from(request, page));
    }

    public static <T> ApiResponse<List<T>> successPageZeroBased(Page<T> page, HttpServletRequest request) {
        return new ApiResponse<>(
                true,
                "OK",
                "Request completed successfully",
                page.getContent(),
                List.of(),
                ResponseMeta.from(request, page, false));
    }

    public static <T> ApiResponse<T> failure(
            String code, String message, List<ApiError> errors, HttpServletRequest request) {
        return new ApiResponse<>(false, code, message, null, errors, ResponseMeta.from(request));
    }

    public static <T> ApiResponse<T> failure(
            String code,
            String message,
            List<ApiError> errors,
            java.util.Map<String, Object> params,
            HttpServletRequest request) {
        return new ApiResponse<>(false, code, message, null, errors, ResponseMeta.from(request), params);
    }
}
