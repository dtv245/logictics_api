package com.company.logicstic.service.payroll.payment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record VerifiedPayrollPaymentEvent(
        String eventId,
        UUID paymentId,
        String outcome,
        BigDecimal amount,
        String currency,
        String providerReference,
        OffsetDateTime occurredAt) {}
