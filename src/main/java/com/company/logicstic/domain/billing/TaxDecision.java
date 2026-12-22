package com.company.logicstic.domain.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Accounting owns this explicit decision; capture actor/time come from the command boundary. */
public record TaxDecision(
        @NotBlank @Pattern(regexp = "REQUIRED|NOT_REQUIRED") String requirement,

        @NotBlank @Size(max = 80) String reasonCode,
        @NotBlank @Size(max = 1000) String reason,
        @NotBlank @Size(max = 1000) String sourceReference,
        UUID assessmentId) {}
