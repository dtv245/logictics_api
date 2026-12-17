package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricAvailability;
import java.math.BigDecimal;

/**
 * Explicit trip mileage for a closed month. Total miles come from
 * {@code trips.actual_distance_miles}; loaded and deadhead miles come from
 * {@code trips.loaded_miles} and {@code trips.empty_miles}. Legacy
 * {@code loads.distance} is never used as an operating-mile source.
 */
public record MonthlyMileageSummary(
        BigDecimal loadedMiles,
        BigDecimal deadheadMiles,
        BigDecimal totalMiles,
        int completedTripCount,
        int excludedTripCount,
        MetricAvailability availability,
        String reason,
        String basis
) {}
