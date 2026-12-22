package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.dto.report.ExecutiveSummaryReport;
import com.company.logicstic.dto.report.MonthlyMileageSummary;
import com.company.logicstic.dto.report.OtdReport;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.calculation.OnTimeCalculator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExecutiveSummaryService {

    private final TruckRepository truckRepository;
    private final CustomerRepository customerRepository;
    private final TripRepository tripRepository;
    private final OnTimeCalculator onTimeCalculator;
    private final MonthlyMileageService monthlyMileageService;
    private final FinancialRoundingPolicy rounding;

    @Autowired
    public ExecutiveSummaryService(
            TruckRepository truckRepository,
            CustomerRepository customerRepository,
            TripRepository tripRepository,
            OnTimeCalculator onTimeCalculator,
            MonthlyMileageService monthlyMileageService,
            FinancialRoundingPolicy rounding) {
        this.truckRepository = truckRepository;
        this.customerRepository = customerRepository;
        this.tripRepository = tripRepository;
        this.onTimeCalculator = onTimeCalculator;
        this.monthlyMileageService = monthlyMileageService;
        this.rounding = rounding;
    }

    @Transactional(readOnly = true)
    public ExecutiveSummaryReport calculate(LocalDate from, LocalDate to, ZoneId zoneId) {
        ZoneId zone = zoneId != null ? zoneId : ZoneOffset.UTC;
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime endExclusive = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        long trucks = truckRepository.count();
        long activeCustomers = customerRepository.countByStatusIgnoreCase("ACTIVE");
        long dispatchedTrucks = tripRepository.countDistinctTrucksDispatchedBetween(start, endExclusive);
        OtdReport otd = onTimeCalculator.calculate(start, endExclusive);
        MonthlyMileageSummary mileage = monthlyMileageService.calculate(start, endExclusive);

        MetricDto fleetSize =
                MetricDto.available("FLEET_SIZE", BigDecimal.valueOf(trucks), "VEHICLES", "TRUCK_TABLE_ALL_STATUSES");
        MetricDto active = MetricDto.available(
                "ACTIVE_CUSTOMERS", BigDecimal.valueOf(activeCustomers), "CUSTOMERS", "CUSTOMER_STATUS_ACTIVE");
        MetricDto onTime = onTimeMetric(otd);
        MetricDto trucksWithLoads = trucksWithLoadsMetric(dispatchedTrucks, trucks);
        MetricDto loadedMiles = loadedMilesMetric(mileage);

        List<String> unavailable = new ArrayList<>();
        unavailable.add("FLEET_UTILIZATION_PCT");
        unavailable.add("DIFOT_PCT");
        if (onTime.availability() == MetricAvailability.UNAVAILABLE) {
            unavailable.add("ON_TIME_DELIVERY_PCT");
        }
        if (loadedMiles.availability() == MetricAvailability.UNAVAILABLE) {
            unavailable.add("LOADED_MILES_PCT");
        }
        if (trucksWithLoads.availability() == MetricAvailability.UNAVAILABLE) {
            unavailable.add("TRUCKS_WITH_LOADS_PCT");
        }

        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("trucks", (int) Math.min(Integer.MAX_VALUE, trucks));
        rows.put("activeCustomers", (int) Math.min(Integer.MAX_VALUE, activeCustomers));
        rows.put("dispatchedTrucksInPeriod", (int) Math.min(Integer.MAX_VALUE, dispatchedTrucks));
        rows.put("eligibleDeliveredLoads", otd.totalEligibleLoads());
        rows.put("completedTripsInPeriod", mileage.completedTripCount());

        return new ExecutiveSummaryReport(
                new ReportPeriodDto(from.toString(), to.toString()),
                OffsetDateTime.now(ZoneOffset.UTC),
                fleetSize,
                active,
                onTime,
                trucksWithLoads,
                loadedMiles,
                MetricDto.unavailable("FLEET_UTILIZATION_PCT", "PERCENT", "NO_VEHICLE_AVAILABILITY_HISTORY"),
                MetricDto.unavailable("DIFOT_PCT", "PERCENT", "DIFOT_NOT_DEFINED_IN_SYSTEM"),
                new ReportCompleteness(
                        rows,
                        unavailable,
                        List.of(
                                "ACTIVE_CUSTOMERS_IS_THE_CURRENT_STATUS_SNAPSHOT_NOT_A_PERIOD_END_HISTORY",
                                "FLEET_SIZE_COUNTS_ALL_TRUCK_ROWS_INCLUDING_INACTIVE",
                                "TRUCKS_WITH_LOADS_USES_DISPATCHED_TRIPS_IN_PERIOD_OVER_ALL_TRUCKS",
                                "FLEET_UTILIZATION_REQUIRES_A_VEHICLE_AVAILABILITY_HISTORY",
                                "DIFOT_HAS_NO_DEFINED_SOURCE_IN_CURRENT_SCHEMA")));
    }

    private MetricDto onTimeMetric(OtdReport otd) {
        if (otd == null || otd.totalEligibleLoads() == 0 || otd.otdPercentage() == null) {
            return MetricDto.unavailable("ON_TIME_DELIVERY_PCT", "PERCENT", "NO_DELIVERED_LOADS_IN_PERIOD");
        }
        return MetricDto.available(
                "ON_TIME_DELIVERY_PCT",
                otd.otdPercentage(),
                "PERCENT",
                BigDecimal.valueOf(otd.onTimeLoads()),
                BigDecimal.valueOf(otd.totalEligibleLoads()),
                "DELIVERED_LOADS_WITH_REQUESTED_DELIVERY_DATE");
    }

    private MetricDto trucksWithLoadsMetric(long dispatchedTrucks, long trucks) {
        if (trucks == 0) {
            return MetricDto.unavailable("TRUCKS_WITH_LOADS_PCT", "PERCENT", "NO_TRUCKS_IN_FLEET");
        }
        BigDecimal pct =
                rounding.divide(BigDecimal.valueOf(dispatchedTrucks * 100L), BigDecimal.valueOf(trucks), 2, REPORT);
        return MetricDto.available(
                "TRUCKS_WITH_LOADS_PCT",
                pct,
                "PERCENT",
                BigDecimal.valueOf(dispatchedTrucks),
                BigDecimal.valueOf(trucks),
                "DISPATCHED_TRIPS_IN_PERIOD_OVER_ALL_TRUCKS");
    }

    private MetricDto loadedMilesMetric(MonthlyMileageSummary mileage) {
        if (mileage == null || mileage.availability() == MetricAvailability.UNAVAILABLE) {
            String reason = mileage == null ? "NO_TRIP_MILEAGE_SOURCE" : mileage.reason();
            return MetricDto.unavailable("LOADED_MILES_PCT", "PERCENT", reason);
        }
        BigDecimal denominator = mileage.loadedMiles().add(mileage.deadheadMiles());
        if (denominator.signum() == 0) {
            return MetricDto.unavailable("LOADED_MILES_PCT", "PERCENT", "ZERO_RECORDED_LOADED_AND_DEADHEAD_MILES");
        }
        BigDecimal pct =
                rounding.divide(mileage.loadedMiles().multiply(BigDecimal.valueOf(100L)), denominator, 2, REPORT);
        if (mileage.availability() == MetricAvailability.PARTIAL) {
            return MetricDto.partial(
                    "LOADED_MILES_PCT",
                    pct,
                    "PERCENT",
                    mileage.loadedMiles(),
                    denominator,
                    "TRIPS_LOADED_AND_EMPTY_MILES",
                    mileage.reason());
        }
        return MetricDto.available(
                "LOADED_MILES_PCT", pct, "PERCENT", mileage.loadedMiles(), denominator, "TRIPS_LOADED_AND_EMPTY_MILES");
    }
}
