package com.company.logicstic.dto.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CreatePaymentRequest(
        @NotBlank @Pattern(regexp = "(?i)PENDING") String status,

        @NotNull UUID invoiceId,

        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 16, fraction = 2)
        BigDecimal amountAmount,

        @NotBlank String amountCurrency,
        String description,
        String referenceNumber,

        @NotBlank @Size(max = 200) String idempotencyKey,

        String stripePaymentMethodId,
        String stripePaymentIntentId,
        @Null OffsetDateTime recordedAt,
        // Billing address
        @NotBlank String billingAddressLine1,
        String billingAddressLine2,
        @NotBlank String billingAddressCity,
        @NotBlank String billingAddressState,
        @NotBlank String billingAddressZipCode,
        @NotBlank String billingAddressCountry) {}
