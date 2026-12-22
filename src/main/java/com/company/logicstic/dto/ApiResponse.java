package com.company.logicstic.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;

@Schema(
        description =
                "Stable JSON envelope for successful operations. Paginated list items remain in data; pagination is in meta.pagination.")
public record ApiResponse<T>(
        @Schema(description = "True when the request completed successfully.", example = "true")
        boolean success,

        @Schema(description = "Stable application response code.", example = "OK")
        String code,

        @Schema(description = "Human-readable response message.", example = "Request completed successfully")
        String message,

        @Schema(description = "Resource, resource list, or command result returned by the operation.")
        T data,

        @Schema(description = "Empty for successful responses; field-level details are used for errors.")
        List<ApiError> errors,

        @Schema(description = "Timestamp, request path, request ID and optional pagination metadata.")
        ResponseMeta meta,

        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "Optional extension parameters; omitted for successful responses.", nullable = true)
        Map<String, Object> params) {
    public ApiResponse {
        errors = errors == null ? List.of() : List.copyOf(errors);
        params = params == null ? null : Map.copyOf(params);
    }

    public ApiResponse(boolean success, String code, String message, T data, List<ApiError> errors, ResponseMeta meta) {
        this(success, code, message, data, errors, meta, success ? null : Map.of());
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
            Map<String, Object> params,
            HttpServletRequest request) {
        return new ApiResponse<>(false, code, message, null, errors, ResponseMeta.from(request), params);
    }
}
