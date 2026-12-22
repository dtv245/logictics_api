package com.company.logicstic.dto;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.data.domain.Page;

/**
 * Metadata included in every API response for traceability and debugging.
 *
 * @param timestamp The server time when the response was generated
 * @param path      The request URI that generated this response
 * @param requestId Validated correlation ID, generated when the caller does not supply one
 */
@io.swagger.v3.oas.annotations.media.Schema(
        name = "ResponseMeta",
        description = "Request tracing metadata and optional pagination metadata.")
public record ResponseMeta(
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "UTC time at which the response was created.",
                format = "date-time",
                example = "2026-11-07T06:30:00Z")
        Instant timestamp,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Request path that produced the response; query parameters are omitted.",
                format = "uri-reference",
                example = "/api/loads")
        String path,

        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Correlation identifier echoed in the X-Request-Id response header.",
                example = "93c9b64a-45db-4074-9f2f-7e84f4e6fb6d")
        String requestId,

        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        @io.swagger.v3.oas.annotations.media.Schema(
                description = "Pagination metadata for list responses; page numbering is endpoint-specific.",
                nullable = true)
        PageInfo pagination) {
    public ResponseMeta(Instant timestamp, String path, String requestId) {
        this(timestamp, path, requestId, null);
    }

    public static ResponseMeta from(HttpServletRequest request) {
        return new ResponseMeta(
                Instant.now(), request.getRequestURI(), com.company.logicstic.config.RequestIds.getOrCreate(request));
    }

    public static ResponseMeta from(HttpServletRequest request, Page<?> page) {
        return from(request, page, true);
    }

    public static ResponseMeta from(HttpServletRequest request, Page<?> page, boolean oneBased) {
        return new ResponseMeta(
                Instant.now(),
                request.getRequestURI(),
                com.company.logicstic.config.RequestIds.getOrCreate(request),
                oneBased ? PageInfo.ofOneBased(page) : PageInfo.of(page));
    }
}
