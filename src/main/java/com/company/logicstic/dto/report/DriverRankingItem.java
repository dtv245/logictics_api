package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricDto;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * One driver in the ranking. Without a delivered load in the period there is nothing to judge:
 * {@code onTimePercent} and {@code score} are null and {@code scoreMetric} says why.
 */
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
        MetricDto scoreMetric,
        @JsonProperty("isMock") boolean isMock) {}
