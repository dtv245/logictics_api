package com.company.logicstic.service.calculation;

import com.company.logicstic.common.BusinessPeriod;
import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.common.enums.InvoiceStatus;
import com.company.logicstic.dto.report.DriverRankingItem;
import com.company.logicstic.dto.report.DriverRankingReport;
import com.company.logicstic.dto.report.DriverRankingWeights;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.repository.DriverRankingReadRepository;
import com.company.logicstic.repository.DriverRankingReadRepository.DriverMiles;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckDeliveries;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckDrivers;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckExceptions;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckInvoices;
import com.company.logicstic.repository.EmployeeRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DriverRankingService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal POINTS_PER_EXCEPTION = BigDecimal.TWO;
    private static final BigDecimal FULL_MILES = BigDecimal.valueOf(15000);
    private static final BigDecimal FULL_REVENUE = BigDecimal.valueOf(50000);

    private final EmployeeRepository employeeRepository;
    private final DriverRankingReadRepository rankingRepository;
    private final ZoneId appZoneId;

    /** What one driver did in the period. */
    private record Work(BigDecimal miles, long delivered, long onTime, long exceptions, BigDecimal revenue) {
        private static final Work NONE = new Work(BigDecimal.ZERO, 0, 0, 0, BigDecimal.ZERO);

        private Work plus(Work other) {
            return new Work(
                    miles.add(other.miles),
                    delivered + other.delivered,
                    onTime + other.onTime,
                    exceptions + other.exceptions,
                    revenue.add(other.revenue));
        }
    }

    @Transactional(readOnly = true)
    public DriverRankingReport getRanking(LocalDate from, LocalDate to, String currency, String sortBy, int limit) {
        String reportCurrency = CurrencyGuard.normalize(currency != null ? currency : "USD");
        String sortCriterion = (sortBy == null || sortBy.isBlank()) ? "score" : sortBy.trim();
        int maxLimit = Math.max(1, limit > 0 ? limit : 10);

        List<Employee> drivers = employeeRepository.findAllByEmployeeType(EmployeeType.DRIVER);
        List<DriverRankingItem> ranked = List.of();
        if (!drivers.isEmpty()) {
            Map<UUID, Work> work = workByDriver(from, to, reportCurrency);
            List<DriverRankingItem> items = withScores(drivers.stream()
                    .map(driver -> item(driver, work.getOrDefault(driver.getId(), Work.NONE)))
                    .toList());
            items.sort(order(sortCriterion));
            ranked = withRanks(items.subList(0, Math.min(maxLimit, items.size())));
        }
        return new DriverRankingReport(
                new ReportPeriodDto(from != null ? from.toString() : null, to != null ? to.toString() : null),
                reportCurrency,
                sortCriterion,
                ranked,
                DriverRankingWeights.DEFAULT,
                false);
    }

    /** Miles come from the driver's trips; everything else from the loads of the driver's truck. */
    private Map<UUID, Work> workByDriver(LocalDate from, LocalDate to, String currency) {
        BusinessPeriod period = BusinessPeriod.of(from, to, appZoneId);
        OffsetDateTime start = period.start();
        OffsetDateTime end = period.end();

        Map<UUID, TruckDeliveries> deliveries =
                byTruck(rankingRepository.countDeliveriesByTruck(start, end), TruckDeliveries::truckId);
        Map<UUID, TruckExceptions> exceptions =
                byTruck(rankingRepository.countExceptionsByTruck(start, end), TruckExceptions::truckId);
        Map<UUID, BigDecimal> revenue = revenueByTruck(rankingRepository.sumInvoicesByTruck(start, end), currency);

        Map<UUID, Work> work = new HashMap<>();
        for (DriverMiles driver : rankingRepository.sumMilesByDriver(start, end)) {
            work.merge(driver.driverId(), new Work(driver.miles(), 0, 0, 0, BigDecimal.ZERO), Work::plus);
        }
        for (TruckDrivers truck : rankingRepository.findTruckDrivers()) {
            TruckDeliveries delivered = deliveries.get(truck.truckId());
            if (delivered == null) {
                continue;
            }
            TruckExceptions reported = exceptions.get(truck.truckId());
            Work ofTruck = new Work(
                    BigDecimal.ZERO,
                    delivered.delivered(),
                    delivered.onTime(),
                    reported == null ? 0 : reported.exceptions(),
                    revenue.getOrDefault(truck.truckId(), BigDecimal.ZERO));
            if (truck.mainDriverId() != null) {
                work.merge(truck.mainDriverId(), ofTruck, Work::plus);
            }
            // One person in both seats still did the work once.
            if (truck.secondaryDriverId() != null && !truck.secondaryDriverId().equals(truck.mainDriverId())) {
                work.merge(truck.secondaryDriverId(), ofTruck, Work::plus);
            }
        }
        return work;
    }

    /** Issued invoices only, and only in the report currency: amounts in two currencies cannot be added. */
    private static Map<UUID, BigDecimal> revenueByTruck(List<TruckInvoices> invoices, String currency) {
        Map<UUID, BigDecimal> revenue = new HashMap<>();
        for (TruckInvoices sum : invoices) {
            if (InvoiceStatus.fromString(sum.status()).countsAsRevenue()
                    && currency.equals(CurrencyGuard.normalize(sum.currency()))) {
                revenue.merge(sum.truckId(), sum.subtotal(), BigDecimal::add);
            }
        }
        return revenue;
    }

    private static <T> Map<UUID, T> byTruck(List<T> rows, Function<T, UUID> truckId) {
        return rows.stream().collect(Collectors.toMap(truckId, Function.identity()));
    }

    private static DriverRankingItem item(Employee driver, Work work) {
        BigDecimal onTimePercent = work.delivered() > 0
                ? BigDecimal.valueOf(work.onTime() * 100)
                        .divide(BigDecimal.valueOf(work.delivered()), 1, RoundingMode.HALF_UP)
                : null;
        BigDecimal revenuePerMile = work.miles().signum() > 0
                ? work.revenue().divide(work.miles(), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        return new DriverRankingItem(
                driver.getId().toString(),
                name(driver),
                null,
                0,
                null,
                Math.toIntExact(work.delivered()),
                work.miles().setScale(1, RoundingMode.HALF_UP),
                onTimePercent,
                work.revenue().setScale(2, RoundingMode.HALF_UP),
                work.revenue().multiply(new BigDecimal("0.30")).setScale(2, RoundingMode.HALF_UP),
                revenuePerMile,
                Math.toIntExact(work.exceptions()),
                null,
                false);
    }

    private static String name(Employee driver) {
        String name = (driver.getFirstName() != null ? driver.getFirstName() : "") + " "
                + (driver.getLastName() != null ? driver.getLastName() : "").trim();
        return name.isBlank() ? "Driver " + driver.getId().toString().substring(0, 8) : name.trim();
    }

    private static List<DriverRankingItem> withScores(List<DriverRankingItem> items) {
        BigDecimal mostMiles = highest(items, DriverRankingItem::totalMiles, FULL_MILES);
        BigDecimal mostRevenue = highest(items, DriverRankingItem::revenue, FULL_REVENUE);
        List<DriverRankingItem> scored = new ArrayList<>();
        for (DriverRankingItem item : items) {
            scored.add(with(item, 0, score(item, mostMiles, mostRevenue)));
        }
        return scored;
    }

    /** No delivered load means no score; the weights of the other parts are not spread over the gap. */
    private static BigDecimal score(DriverRankingItem item, BigDecimal mostMiles, BigDecimal mostRevenue) {
        if (item.onTimePercent() == null) {
            return null;
        }
        DriverRankingWeights weights = DriverRankingWeights.DEFAULT;
        BigDecimal score = weights.onTimeWeight()
                .multiply(item.onTimePercent())
                .add(weights.productivityWeight().multiply(percentOf(item.totalMiles(), mostMiles)))
                .add(weights.revenueWeight().multiply(percentOf(item.revenue(), mostRevenue)))
                .subtract(POINTS_PER_EXCEPTION.multiply(BigDecimal.valueOf(item.exceptionsCount())));
        return score.max(BigDecimal.ZERO).min(HUNDRED).setScale(1, RoundingMode.HALF_UP);
    }

    /** The best value among the drivers earns full points; the fallback applies when nobody has any. */
    private static BigDecimal highest(
            List<DriverRankingItem> items, Function<DriverRankingItem, BigDecimal> value, BigDecimal fallback) {
        BigDecimal highest = items.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::max);
        return highest.signum() > 0 ? highest : fallback;
    }

    private static BigDecimal percentOf(BigDecimal value, BigDecimal highest) {
        return value.multiply(HUNDRED).divide(highest, 10, RoundingMode.HALF_UP).min(HUNDRED);
    }

    private static Comparator<DriverRankingItem> order(String criterion) {
        Function<DriverRankingItem, BigDecimal> key = switch (criterion.toLowerCase(Locale.ROOT)) {
            case "revenue" -> DriverRankingItem::revenue;
            case "totalmiles" -> DriverRankingItem::totalMiles;
            case "ontimepercent" -> DriverRankingItem::onTimePercent;
            default -> DriverRankingItem::score;
        };
        return Comparator.comparing(key, Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private static List<DriverRankingItem> withRanks(List<DriverRankingItem> items) {
        List<DriverRankingItem> ranked = new ArrayList<>();
        for (DriverRankingItem item : items) {
            ranked.add(with(item, ranked.size() + 1, item.score()));
        }
        return ranked;
    }

    private static DriverRankingItem with(DriverRankingItem item, int rank, BigDecimal score) {
        return new DriverRankingItem(
                item.driverId(),
                item.driverName(),
                item.avatarUrl(),
                rank,
                score,
                item.completedLoads(),
                item.totalMiles(),
                item.onTimePercent(),
                item.revenue(),
                item.driverPay(),
                item.revenuePerMile(),
                item.exceptionsCount(),
                score == null
                        ? MetricDto.unavailable("DRIVER_SCORE", "POINT", "INSUFFICIENT_DATA")
                        : MetricDto.available("DRIVER_SCORE", score, "POINT", "ON_TIME_MILES_REVENUE_V1"),
                false);
    }
}
