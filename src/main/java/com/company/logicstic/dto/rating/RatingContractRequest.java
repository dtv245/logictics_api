package com.company.logicstic.dto.rating;

import com.company.logicstic.validation.EffectiveDateRange;
import com.company.logicstic.validation.EffectiveDateRangeAware;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

@EffectiveDateRange
public record RatingContractRequest(
        @NotNull UUID customerId,
        @NotBlank String currency,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo
) implements EffectiveDateRangeAware { }
