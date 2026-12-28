package com.company.logicstic.service.calculation;

import com.company.logicstic.common.BusinessPeriod;
import com.company.logicstic.common.CurrencyGuard;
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
import com.company.logicstic.repository.DriverRankingReadRepository.TruckRevenue;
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
            Map<UUID, Work> work = workByDriver(from, to);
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
    private Map<UUID, Work> workByDriver(LocalDate from, LocalDate to) {
        BusinessPeriod period = BusinessPeriod.of(from, to, appZoneId);
        OffsetDateTime start = period.start();
        OffsetDateTime end = period.end();

        Map<UUID, TruckDeliveries> deliveries =
                byTruck(rankingRepository.countDeliveriesByTruck(start, end), TruckDeliveries::truckId);
        Map<UUID, TruckExceptions> exceptions =
                byTruck(rankingRepository.countExceptionsByTruck(start, end), TruckExceptions::truckId);
        Map<UUID, TruckRevenue> revenue =
                byTruck(rankingRepository.sumInvoicesByTruck(start, end), TruckRevenue::truckId);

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
            TruckRevenue invoiced = revenue.get(truck.truckId());
            Work ofTruck = new Work(
                    BigDecimal.ZERO,
                    delivered.delivered(),
                    delivered.onTime(),
                    reported == null ? 0 : reported.exceptions(),
                    invoiced == null ? BigDecimal.ZERO : invoiced.revenue());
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

    private static <T> Map<UUID, T> byTruck(List<T> rows, Function<T, UUID> truckId) {
        return rows.stream().collect(Collectors.toMap(truckId, Function.identity()));
    }

    private static DriverRankingItem item(Employee driver, Work work) {
        BigDecimal onTimePercent = work.delivered() > 0
                ? BigDecimal.valueOf(work.onTime() * 100.0 / work.delivered()).setScale(1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(100.0);
        BigDecimal revenuePerMile = work.miles().signum() > 0
                ? work.revenue().divide(work.miles(), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        return new DriverRankingItem(
                driver.getId().toString(),
                name(driver),
                null,
                0,
                BigDecimal.ZERO,
                Math.toIntExact(work.delivered()),
                work.miles().setScale(1, RoundingMode.HALF_UP),
                onTimePercent,
                work.revenue().setScale(2, RoundingMode.HALF_UP),
                work.revenue().multiply(new BigDecimal("0.30")).setScale(2, RoundingMode.HALF_UP),
                revenuePerMile,
                Math.toIntExact(work.exceptions()),
                false);
    }

    private static String name(Employee driver) {
        String name = (driver.getFirstName() != null ? driver.getFirstName() : "") + " "
                + (driver.getLastName() != null ? driver.getLastName() : "").trim();
        return name.isBlank() ? "Driver " + driver.getId().toString().substring(0, 8) : name.trim();
    }

    private static List<DriverRankingItem> withScores(List<DriverRankingItem> items) {
        double maxMiles = items.stream()
                .mapToDouble(i -> i.totalMiles().doubleValue())
                .max()
                .orElse(0);
        double maxRevenue =
                items.stream().mapToDouble(i -> i.revenue().doubleValue()).max().orElse(0);
        double milesScale = maxMiles > 0 ? maxMiles : 15000.0;
        double revenueScale = maxRevenue > 0 ? maxRevenue : 50000.0;

        List<DriverRankingItem> scored = new ArrayList<>();
        for (DriverRankingItem item : items) {
            double otdScore = Math.min(100.0, Math.max(0.0, item.onTimePercent().doubleValue())) * 0.4;
            double prodScore = Math.min(1.0, item.totalMiles().doubleValue() / milesScale) * 0.3 * 100.0;
            double revScore = Math.min(1.0, item.revenue().doubleValue() / revenueScale) * 0.3 * 100.0;
            double penalty = item.exceptionsCount() * 2.0;
            double clamped = Math.max(0.0, Math.min(100.0, otdScore + prodScore + revScore - penalty));
            scored.add(with(item, 0, BigDecimal.valueOf(clamped).setScale(1, RoundingMode.HALF_UP)));
        }
        return scored;
    }

    private static Comparator<DriverRankingItem> order(String criterion) {
        Function<DriverRankingItem, BigDecimal> key = switch (criterion.toLowerCase(Locale.ROOT)) {
            case "revenue" -> DriverRankingItem::revenue;
            case "totalmiles" -> DriverRankingItem::totalMiles;
            case "ontimepercent" -> DriverRankingItem::onTimePercent;
            default -> DriverRankingItem::score;
        };
        return Comparator.comparing(key).reversed();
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
                false);
    }
}
