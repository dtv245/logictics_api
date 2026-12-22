package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricDto;
import java.math.BigDecimal;

public record FuelReport(
        BigDecimal totalFuelCost,
        BigDecimal totalGallons,
        BigDecimal averageCostPerGallon,
        String currency,
        MetricDto mpg) {}
