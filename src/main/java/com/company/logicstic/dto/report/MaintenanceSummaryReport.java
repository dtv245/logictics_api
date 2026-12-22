package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricAvailability;
import java.math.BigDecimal;

public record MaintenanceSummaryReport(
        BigDecimal totalLaborCost,
        BigDecimal totalPartsCost,
        BigDecimal totalCost,
        String currency,
        int recordCount,
        MetricAvailability currencyAvailability,
        String currencyAvailabilityReason) {}
