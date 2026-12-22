package com.company.logicstic.dto.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(
        @NotBlank String name,
        @Email String email,
        String phone,
        @NotBlank String status,
        String notes,
        String taxId,
        @NotNull Boolean isVatExempt,
        String addressLine1,
        String addressLine2,
        String addressCity,
        String addressState,
        String addressZipCode,
        String addressCountry,

        @PositiveOrZero(message = "Payment terms days must not be negative")
        Integer paymentTermsDays,

        @Pattern(regexp = "^[A-Z]{3}$", message = "Default currency must be a 3-letter ISO 4217 code")
        String defaultCurrency,

        @Pattern(
                regexp = "^\\s*[A-Za-z0-9][A-Za-z0-9_-]{0,31}\\s*$",
                message = "Customer code: up to 32 letters, digits, '-' or '_'")
        String code,

        @Size(max = 200) String contactName,
        @Size(max = 50) String contactPhone) {}
