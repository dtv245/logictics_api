package com.company.logicstic.service.report;

import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.dto.report.MonthlyMileageSummary;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.repository.TripRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds mileage from explicit trip columns only. It never substitutes
 * {@code Load.distance}, and it reports excluded rows instead of treating a
 * missing value as zero.
 */
@Service
@RequiredArgsConstructor
public class MonthlyMileageService {

    private static final String BASIS = "TRIPS_COMPLETED_AT_IN_PERIOD";

    private final TripRepository tripRepository;

    @Transactional(readOnly = true)
    public MonthlyMileageSummary calculate(OffsetDateTime from, OffsetDateTime to) {
        List<Trip> completed = tripRepository.findCompletedBetween(from, to);
        if (completed.isEmpty()) {
            return new MonthlyMileageSummary(
                    null, null, null, 0, 0, MetricAvailability.UNAVAILABLE, "NO_COMPLETED_TRIPS_IN_PERIOD", BASIS);
        }

        BigDecimal loaded = BigDecimal.ZERO;
        BigDecimal deadhead = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        int valid = 0;
        int excluded = 0;
        for (Trip trip : completed) {
            if (!hasCompleteMileage(trip)) {
                excluded++;
                continue;
            }
            loaded = loaded.add(trip.getLoadedMiles());
            deadhead = deadhead.add(trip.getEmptyMiles());
            total = total.add(trip.getActualDistanceMiles());
            valid++;
        }

        if (valid == 0) {
            return new MonthlyMileageSummary(
                    null,
                    null,
                    null,
                    completed.size(),
                    excluded,
                    MetricAvailability.UNAVAILABLE,
                    "NO_VALID_TRIP_MILEAGE_ROWS",
                    BASIS);
        }

        return new MonthlyMileageSummary(
                loaded.setScale(3, RoundingMode.HALF_UP),
                deadhead.setScale(3, RoundingMode.HALF_UP),
                total.setScale(3, RoundingMode.HALF_UP),
                completed.size(),
                excluded,
                excluded == 0 ? MetricAvailability.AVAILABLE : MetricAvailability.PARTIAL,
                excluded == 0 ? null : "TRIPS_MISSING_OR_INCONSISTENT_MILEAGE",
                BASIS);
    }

    private boolean hasCompleteMileage(Trip trip) {
        if (trip.getActualDistanceMiles() == null || trip.getLoadedMiles() == null || trip.getEmptyMiles() == null) {
            return false;
        }
        if (trip.getActualDistanceMiles().signum() < 0
                || trip.getLoadedMiles().signum() < 0
                || trip.getEmptyMiles().signum() < 0) {
            return false;
        }
        return trip.getActualDistanceMiles().compareTo(trip.getLoadedMiles().add(trip.getEmptyMiles())) >= 0;
    }
}
