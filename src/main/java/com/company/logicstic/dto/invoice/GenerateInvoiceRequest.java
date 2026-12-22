package com.company.logicstic.dto.invoice;

import com.company.logicstic.domain.billing.TaxDecision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GenerateInvoiceRequest(
        @NotBlank @Size(max = 120) String idempotencyKey,
        @NotNull UUID snapshotId,
        @NotNull @Valid TaxDecision taxDecision,
        @NotNull List<@NotNull @Valid LineTax> lineTaxes) {
    public record LineTax(
            @NotBlank String componentType,
            @NotNull UUID sourceId,
            @NotNull @DecimalMin("0") BigDecimal taxAmount) {}
}
