package com.company.logicstic.dto.payroll;

import com.company.logicstic.validation.EffectiveDateRange;
import com.company.logicstic.validation.EffectiveDateRangeAware;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@EffectiveDateRange
public record DriverPayPolicyRequest(
        @NotBlank @Size(max = 80) String policyCode,
        @NotBlank @Size(max = 200) String name,
        UUID driverId,

        @NotBlank @Pattern(regexp = "PER_MILE|PER_LOAD|PERCENT_REVENUE|HOURLY|DAILY|FLAT_RATE")
        String payMethod,

        @PositiveOrZero @Digits(integer = 13, fraction = 6) BigDecimal perMileRate,
        @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal perLoadRate,
        @PositiveOrZero @Digits(integer = 13, fraction = 6) BigDecimal hourlyRate,
        @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal dailyRate,
        @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal flatRate,

        @DecimalMin("0.0") @DecimalMax("1.0") @Digits(integer = 3, fraction = 6)
        BigDecimal revenuePercentage,

        @Size(max = 40) String mileageBasis,
        @Size(max = 50) String revenueBasis,
        @PositiveOrZero @Digits(integer = 13, fraction = 6) BigDecimal detentionRate,
        @PositiveOrZero Integer detentionFreeMinutes,
        @Positive Integer detentionBlockMinutes,
        @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal layoverRate,
        @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal stopPayRate,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo)
        implements EffectiveDateRangeAware {}
