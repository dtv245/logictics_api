package com.company.logicstic.dto.load;

import jakarta.validation.constraints.NotBlank;

/** Evidence supplied with an intentional business-date command, never inferred from an instant. */
public record PickupBusinessDateProvenance(
        @NotBlank String reasonCode,
        @NotBlank String reason,
        @NotBlank String source) {}
