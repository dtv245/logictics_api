package com.company.logicstic.service.payroll.payment;

import java.math.BigDecimal;
import java.util.UUID;

public record PayrollPaymentInstruction(
        UUID paymentId,
        UUID payrollItemId,
        UUID driverId,
        String idempotencyKey,
        String paymentMethod,
        String currency,
        BigDecimal amount,
        String destinationReference) {}
