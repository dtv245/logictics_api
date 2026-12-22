package com.company.logicstic.dto.payroll;

import com.company.logicstic.entity.PayPeriod;
import java.time.LocalDate;
import java.util.UUID;

public record PayPeriodView(
        UUID id, String periodCode, LocalDate startDate, LocalDate endDate, LocalDate paymentDate, String status) {
    public static PayPeriodView from(PayPeriod period) {
        return new PayPeriodView(
                period.getId(),
                period.getPeriodCode(),
                period.getStartDate(),
                period.getEndDate(),
                period.getPaymentDate(),
                period.getStatus());
    }
}
