package com.company.logicstic.dto.load;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** One cargo line as the client sends it; weight in lbs and volume in ft³ like the load itself. */
public record LoadItemRequest(
        @NotBlank @Size(max = 500) String description,
        @Size(max = 100) String sku,
        @NotNull @Positive Integer quantity,
        @NotBlank String unit,
        @Positive Double weightLbs,
        @Positive Double volumeCuft) {
}
