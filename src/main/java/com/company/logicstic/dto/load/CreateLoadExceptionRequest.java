package com.company.logicstic.dto.load;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public record CreateLoadExceptionRequest(
        @Schema(description = "One of GET /api/meta/enums loadExceptions.type (any letter case)") @NotBlank
        String type,

        @NotBlank @Size(max = 1000) String reason,

        @Schema(description = "When it happened; defaults to now and cannot be in the future")
        OffsetDateTime occurredAt) {}
