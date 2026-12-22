package com.company.logicstic.dto.rating;

import com.company.logicstic.domain.rating.IndexBasedFscPolicy;
import com.company.logicstic.domain.rating.RatingMethod;
import com.company.logicstic.domain.rating.RatingMileageBasis;
import com.company.logicstic.validation.EffectiveDateRange;
import com.company.logicstic.validation.EffectiveDateRangeAware;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@EffectiveDateRange
public record RateRuleRequest(
        @NotNull Integer priority,
        UUID customerId,
        UUID contractId,
        Integer contractVersion,
        String lane,
        String equipment,
        String service,
        String tier,
        @NotBlank String currency,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo,
        @NotNull RatingMethod method,

        @NotNull @DecimalMin("0") BigDecimal baseRate,

        RatingMileageBasis linehaulMileageBasis,
        BigDecimal minimumCharge,
        BigDecimal maximumCharge,
        @Valid IndexBasedFscPolicy fsc)
        implements EffectiveDateRangeAware {}
