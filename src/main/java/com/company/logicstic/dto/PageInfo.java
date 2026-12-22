package com.company.logicstic.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Pagination metadata for list responses.
 */
@io.swagger.v3.oas.annotations.media.Schema(
        name = "PageInfo",
        description =
                "Pagination metadata. The page index retains the endpoint's existing zero-based or one-based convention.")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageInfo {

    @JsonProperty("page")
    @io.swagger.v3.oas.annotations.media.Schema(
            description = "Current page index; numbering follows the endpoint's documented convention.",
            minimum = "0",
            example = "1")
    private int pageNumber;

    @JsonProperty("size")
    @io.swagger.v3.oas.annotations.media.Schema(description = "Requested page size.", minimum = "1", example = "20")
    private int pageSize;

    @JsonProperty("total")
    @io.swagger.v3.oas.annotations.media.Schema(
            description = "Total number of matching items.",
            minimum = "0",
            example = "150")
    private long totalElements;

    @JsonProperty("totalPages")
    @io.swagger.v3.oas.annotations.media.Schema(
            description = "Total number of pages for the current page size.",
            minimum = "0",
            example = "8")
    private int totalPages;

    @JsonProperty("hasNext")
    @io.swagger.v3.oas.annotations.media.Schema(description = "Whether a later page exists.", example = "true")
    private boolean hasNext;

    @JsonProperty("hasPrevious")
    @io.swagger.v3.oas.annotations.media.Schema(description = "Whether an earlier page exists.", example = "false")
    private boolean hasPrevious;

    /**
     * Create PageInfo from Spring's Pageable result
     */
    public static PageInfo of(org.springframework.data.domain.Page<?> page) {
        return PageInfo.builder()
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    /** Create metadata for the existing 1-based list API convention. */
    public static PageInfo ofOneBased(org.springframework.data.domain.Page<?> page) {
        return PageInfo.builder()
                .pageNumber(page.getNumber() + 1)
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }
}
