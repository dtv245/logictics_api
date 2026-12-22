package com.company.logicstic.dto.payroll;

import com.company.logicstic.domain.payroll.PayrollJurisdiction;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CalculatePayrollRequest(
        @NotBlank @Size(max = 120) String idempotencyKey,
        @NotNull UUID payPeriodId,
        @NotBlank String currency,
        @NotNull LocalDate effectiveDate,
        @NotEmpty List<@NotNull UUID> settlementIds,
        Map<UUID, PayrollJurisdiction> jurisdictionOverrides,
        Map<UUID, Map<String, String>> taxInputs,
        List<@NotNull(message = "Supplement entry must not be null") @Valid Supplement> supplements) {
    public record Supplement(
            @NotNull UUID sourceId,
            @NotNull UUID driverId,

            @NotBlank @Pattern(regexp = "DEDUCTION|REIMBURSEMENT")
            String lineClass,

            @NotBlank @Size(max = 300) String description,

            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4)
            BigDecimal amount) {}
}
