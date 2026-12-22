package com.company.logicstic.dto.report;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

public record DriverRankingItem(
        String driverId,
        String driverName,
        String avatarUrl,
        int rank,
        BigDecimal score,
        int completedLoads,
        BigDecimal totalMiles,
        BigDecimal onTimePercent,
        BigDecimal revenue,
        BigDecimal driverPay,
        BigDecimal revenuePerMile,
        int exceptionsCount,
        @JsonProperty("isMock") boolean isMock) {}
