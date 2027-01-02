package com.company.logicstic.service.profitability;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.enums.InvoiceStatus;
import com.company.logicstic.dto.profitability.CostClassificationSummary;
import com.company.logicstic.dto.profitability.LaneProfitabilityReport;
import com.company.logicstic.dto.profitability.LoadFinancialSummary;
import com.company.logicstic.dto.profitability.ProfitabilityMileageMetrics;
import com.company.logicstic.dto.profitability.TruckProfitabilityReport;
import com.company.logicstic.dto.report.LoadProfitabilityReport;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.AccessorialChargeRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.ShipmentCostRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.service.calculation.InvoiceReconciliationService;
import com.company.logicstic.service.cost.AccessorialService;
import com.company.logicstic.service.cost.ShipmentCostEngine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only financial facts. Unknown classification is never silently treated as variable cost. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfitabilityService {
    public static final String CLASSIFICATION_MISSING = ProfitabilityCalculator.CLASSIFICATION_INCOMPLETE;
    private final LoadRepository loadRepository;
    private final InvoiceRepository invoiceRepository;
    private final ShipmentCostRepository shipmentCostRepository;
    private final AccessorialChargeRepository accessorialChargeRepository;
    private final ShipmentCostEngine shipmentCostEngine;
    private final AccessorialService accessorialService;
    private final TripStopRepository tripStopRepository;
    private final FinancialRoundingPolicy rounding;
    private final InvoiceReconciliationService reconciliation;
    private final ProfitabilityCalculator calculator;
    private final LoadFactsReader factsReader;

    public LoadFinancialSummary getLoadFinancialSummary(UUID loadId) {
        Load load = loadRepository
                .findById(loadId)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));
        return summarize(load);
    }

    private LoadFinancialSummary summarize(Load load) {
        UUID loadId = load.getId();
        LoadFacts facts = facts(load);
        LoadFigures figures = figures(facts);
        ProfitabilityMileageMetrics mileage = figures.mileage();
        CostClassificationSummary classification = figures.classification();
        MetricDto margin = legacyMargin(classification.allocatedMarginPercent());
        return new LoadFinancialSummary(
                loadId,
                load.getNumber() == null ? null : load.getNumber().toString(),
                figures.currency(),
                money(load.getDeliveryCostAmount(), figures.currency()), // Context only, never actual revenue.
                figures.revenue(),
                figures.cost().actual(),
                figures.cost().estimated(),
                figures.cost().variance().value(),
                classification.contributionMargin().value(),
                classification.allocatedProfit().value(),
                margin.value(),
                mileage.totalMiles().value(),
                mileage.loadedMiles().value(),
                mileage.emptyMiles().value(),
                mileage.revenuePerTotalMile().value(),
                mileage.costPerTotalMile().value(),
                mileage.breakEvenLoadedRate().value(),
                facts.costs().stream().map(shipmentCostEngine::toView).toList(),
                accessorialChargeRepository.findByLoadId(loadId).stream()
                        .map(accessorialService::toView)
                        .toList(),
                mileage,
                classification.contributionMargin(),
                classification.allocatedProfit(),
                margin,
                figures.cost().variance(),
                classification);
    }

    /** The facts of one load. The lane and truck reports read them for all loads at once instead. */
    private LoadFacts facts(Load load) {
        Map<UUID, Trip> trips = new LinkedHashMap<>();
        for (TripStop stop : tripStopRepository.findByLoadId(load.getId())) {
            if (stop.getTrip() != null) {
                trips.put(stop.getTrip().getId(), stop.getTrip());
            }
        }
        Map<UUID, Set<UUID>> loadsByTrip = new HashMap<>();
        List<ShipmentCost> unallocatedTripCosts = new ArrayList<>();
        for (UUID tripId : trips.keySet()) {
            Set<UUID> onTrip = new HashSet<>();
            for (TripStop stop : tripStopRepository.findByTripIdOrderByOrderAsc(tripId)) {
                if (stop.getLoad() != null) {
                    onTrip.add(stop.getLoad().getId());
                }
            }
            loadsByTrip.put(tripId, onTrip);
            unallocatedTripCosts.addAll(shipmentCostRepository.findByTripIdAndLoadIsNull(tripId));
        }
        return new LoadFacts(
                load,
                invoiceRepository.findAllByLoadId(load.getId()),
                shipmentCostRepository.findByLoadId(load.getId()),
                trips,
                loadsByTrip,
                unallocatedTripCosts);
    }

    private record CostFigures(BigDecimal actual, BigDecimal estimated, MetricDto variance) {}

    /** What the reports add up for one load. */
    private record LoadFigures(
            String currency,
            BigDecimal revenue,
            CostFigures cost,
            ProfitabilityMileageMetrics mileage,
            CostClassificationSummary classification) {}

    private LoadFigures figures(LoadFacts facts) {
        String currency = CurrencyGuard.normalize(facts.load().getDeliveryCostCurrency());
        BigDecimal revenue = revenue(facts.invoices(), currency);
        CostFigures cost = cost(facts.costs(), currency);
        ProfitabilityMileageMetrics mileage = mileageMetrics(facts, revenue, cost.actual());
        return new LoadFigures(
                currency,
                revenue,
                cost,
                mileage,
                calculator.calculate(revenue, currency, facts.costs(), facts.unallocatedTripCosts()));
    }

    private BigDecimal revenue(List<Invoice> invoices, String currency) {
        BigDecimal revenue = BigDecimal.ZERO;
        for (Invoice invoice : invoices) {
            if (!InvoiceStatus.fromString(invoice.getStatus()).countsAsRevenue()) {
                continue;
            }
            if (invoice.getSubtotalAmount() == null) {
                throw new BadRequestException("INVOICE_SUBTOTAL_MISSING", "Eligible invoice requires a subtotal");
            }
            CurrencyGuard.requireSameCurrency(currency, invoice.getSubtotalCurrency());
            reconciliation.reconcileForReport(invoice);
            revenue = revenue.add(invoice.getSubtotalAmount().multiply(BigDecimal.valueOf(invoice.economicSign())));
        }
        return money(revenue, currency);
    }

    private CostFigures cost(List<ShipmentCost> costs, String currency) {
        BigDecimal actual = BigDecimal.ZERO, estimate = BigDecimal.ZERO;
        boolean estimatePresent = false;
        for (ShipmentCost cost : costs) {
            if (!eligibleCost(cost)) {
                continue;
            }
            boolean actualBasis = "ACTUAL".equalsIgnoreCase(cost.getCostBasis());
            boolean estimateBasis = "ESTIMATE".equalsIgnoreCase(cost.getCostBasis());
            if (!actualBasis && !estimateBasis) {
                continue;
            }
            CurrencyGuard.requireSameCurrency(currency, cost.getCurrency());
            if (cost.getAmount() == null) {
                throw new BadRequestException("SHIPMENT_COST_AMOUNT_MISSING", "Eligible cost requires an amount");
            }
            if (actualBasis) {
                actual = actual.add(cost.getAmount());
            } else {
                estimate = estimate.add(cost.getAmount());
                estimatePresent = true;
            }
        }
        if (!estimatePresent) {
            return new CostFigures(
                    money(actual, currency),
                    null,
                    MetricDto.unavailable("COST_VARIANCE", "CURRENCY", "NO_AUTHORITATIVE_COST_ESTIMATE"));
        }
        return new CostFigures(
                money(actual, currency),
                money(estimate, currency),
                MetricDto.available(
                        "COST_VARIANCE",
                        money(actual.subtract(estimate), currency),
                        "CURRENCY",
                        "ACTUAL_MINUS_APPROVED_ESTIMATE"));
    }

    public LoadProfitabilityReport byLoad(UUID loadId, String reportCurrency) {
        LoadFinancialSummary s = getLoadFinancialSummary(loadId);
        if (reportCurrency != null) {
            CurrencyGuard.requireSameCurrency(s.currency(), reportCurrency);
        }
        return new LoadProfitabilityReport(
                loadId,
                s.currency(),
                s.actualInvoicedRevenue(),
                s.actualCost(),
                s.contributionMargin(),
                s.allocatedProfit(),
                s.marginPercentMetric(),
                s.mileageMetrics().revenuePerTotalMile(),
                s.mileageMetrics().costPerTotalMile(),
                s.mileageMetrics().breakEvenLoadedRate(),
                s.estimatedCost(),
                s.costVarianceMetric(),
                s.contributionMarginMetric(),
                s.allocatedProfitMetric(),
                s.costClassification());
    }

    /**
     * One page of load summaries. Paging is mandatory: the per-load fact lookup
     * is several queries, so an unbounded scan turns a single report request
     * into N+1 across the whole tenant history.
     */
    public Page<LoadFinancialSummary> getAllLoadFinancialSummaries(Integer page, Integer pageSize) {
        Pageable pageable = PaginationValidator.pageRequest(
                PaginationValidator.validatePage(page),
                PaginationValidator.validatePageSize(pageSize),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        // Never hide invalid financial records behind catch-and-skip behavior.
        return loadRepository.findAll(pageable).map(this::summarize);
    }

    private record LaneKey(String origin, String destination, String currency) {}

    /** Loads delivered on the business days {@code from} to {@code to}; without any date, every load. */
    public List<LaneProfitabilityReport> getLaneProfitabilityReports(LocalDate from, LocalDate to) {
        Map<LaneKey, List<LoadFigures>> groups = new LinkedHashMap<>();
        for (LoadFacts facts : factsReader.read(from, to)) {
            LoadFigures figures = figures(facts);
            var key = new LaneKey(
                    state(facts.load().getOriginAddressState()),
                    state(facts.load().getDestinationAddressState()),
                    figures.currency());
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(figures);
        }
        List<LaneProfitabilityReport> reports = new ArrayList<>();
        groups.forEach((key, loads) -> {
            Totals t = totals(loads);
            MetricDto rpm = ratio(
                    "REVENUE_PER_MILE", t.revenue(), t.miles(), t.milesMetric().reason());
            CostClassificationSummary classification = calculator.aggregate(
                    key.currency(),
                    loads.stream().map(LoadFigures::classification).toList());
            reports.add(new LaneProfitabilityReport(
                    key.origin(),
                    key.destination(),
                    key.currency(),
                    loads.size(),
                    t.revenue(),
                    t.cost(),
                    classification.allocatedProfit().value(),
                    legacyMargin(classification.allocatedMarginPercent()).value(),
                    t.miles(),
                    rpm.value(),
                    t.milesMetric(),
                    rpm,
                    classification.allocatedProfit(),
                    legacyMargin(classification.allocatedMarginPercent()),
                    classification));
        });
        return reports;
    }

    private record TruckKey(UUID truckId, String currency) {}

    /** Loads delivered on the business days {@code from} to {@code to}; without any date, every load. */
    public List<TruckProfitabilityReport> getTruckProfitabilityReports(LocalDate from, LocalDate to) {
        Map<TruckKey, List<LoadFigures>> groups = new LinkedHashMap<>();
        Map<UUID, String> numbers = new HashMap<>();
        for (LoadFacts facts : factsReader.read(from, to)) {
            LoadFigures figures = figures(facts);
            Truck truck = historicalTruck(facts.trips().values());
            UUID id = truck == null ? null : truck.getId();
            if (truck != null) {
                numbers.put(id, truck.getNumber());
            }
            groups.computeIfAbsent(new TruckKey(id, figures.currency()), ignored -> new ArrayList<>())
                    .add(figures);
        }
        List<TruckProfitabilityReport> reports = new ArrayList<>();
        groups.forEach((key, loads) -> {
            Totals t = totals(loads);
            MetricDto cpm =
                    ratio("COST_PER_MILE", t.cost(), t.miles(), t.milesMetric().reason());
            CostClassificationSummary classification = calculator.aggregate(
                    key.currency(),
                    loads.stream().map(LoadFigures::classification).toList());
            MetricDto attribution = key.truckId() == null
                    ? MetricDto.unavailable("TRUCK_ATTRIBUTION", null, "NO_SINGLE_HISTORICAL_TRUCK_ATTRIBUTION")
                    : MetricDto.available("TRUCK_ATTRIBUTION", null, null, "TRIP_TRUCK_HISTORY");
            reports.add(new TruckProfitabilityReport(
                    key.truckId(),
                    key.truckId() == null ? "UNALLOCATED" : numbers.get(key.truckId()),
                    key.currency(),
                    loads.size(),
                    t.revenue(),
                    t.cost(),
                    classification.allocatedProfit().value(),
                    legacyMargin(classification.allocatedMarginPercent()).value(),
                    t.miles(),
                    cpm.value(),
                    t.milesMetric(),
                    cpm,
                    classification.allocatedProfit(),
                    legacyMargin(classification.allocatedMarginPercent()),
                    attribution,
                    classification));
        });
        return reports;
    }

    /** The truck of every trip of a load, or null when there is no trip or not one single truck. */
    private Truck historicalTruck(Collection<Trip> trips) {
        Truck truck = null;
        for (Trip trip : trips) {
            if (trip.getTruck() == null
                    || (truck != null && !truck.getId().equals(trip.getTruck().getId()))) {
                return null;
            }
            truck = trip.getTruck();
        }
        return truck;
    }

    private record Totals(BigDecimal revenue, BigDecimal cost, BigDecimal miles, MetricDto milesMetric) {}

    private Totals totals(List<LoadFigures> loads) {
        BigDecimal revenue = loads.stream().map(LoadFigures::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cost = loads.stream().map(load -> load.cost().actual()).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<MetricDto> mileages =
                loads.stream().map(load -> load.mileage().totalMiles()).toList();
        boolean complete = mileages.stream().allMatch(miles -> miles.availability() == MetricAvailability.AVAILABLE);
        BigDecimal miles =
                complete ? mileages.stream().map(MetricDto::value).reduce(BigDecimal.ZERO, BigDecimal::add) : null;
        MetricDto metric = complete
                ? MetricDto.available("TOTAL_MILES", miles, "MILE", "EXPLICIT_TRIP_MILEAGE_V3")
                : MetricDto.unavailable(
                        "TOTAL_MILES", "MILE", "ONE_OR_MORE_LOADS_HAVE_NO_UNAMBIGUOUS_EXPLICIT_MILEAGE");
        return new Totals(revenue, cost, miles, metric);
    }

    private ProfitabilityMileageMetrics mileageMetrics(LoadFacts facts, BigDecimal revenue, BigDecimal cost) {
        if (facts.trips().isEmpty()) {
            return unavailableMileage("LOAD_HAS_NO_TRIP_ATTRIBUTION");
        }
        BigDecimal total = BigDecimal.ZERO, loaded = BigDecimal.ZERO, empty = BigDecimal.ZERO;
        boolean totalComplete = true, loadedComplete = true, emptyComplete = true;
        String reason = "EXPLICIT_LOAD_MILEAGE_NOT_AVAILABLE";
        Set<UUID> thisLoadOnly = Set.of(facts.load().getId());
        for (Trip trip : facts.trips().values()) {
            if (!thisLoadOnly.equals(facts.loadsByTrip().get(trip.getId()))) {
                return unavailableMileage("TRIP_MILEAGE_CANNOT_BE_ATTRIBUTED_ACROSS_MULTIPLE_LOADS");
            }
            BigDecimal actual = trip.getActualDistanceMiles(), l = trip.getLoadedMiles(), e = trip.getEmptyMiles();
            if (!nonNegative(actual)) {
                totalComplete = false;
            } else {
                total = total.add(actual);
            }
            if (!nonNegative(l) || actual == null || l.compareTo(actual) > 0) {
                loadedComplete = false;
            } else {
                loaded = loaded.add(l);
            }
            if (!nonNegative(e) || actual == null || e.compareTo(actual) > 0) {
                emptyComplete = false;
            } else {
                empty = empty.add(e);
            }
            if (nonNegative(actual)
                    && nonNegative(l)
                    && nonNegative(e)
                    && l.add(e).compareTo(actual) != 0) {
                loadedComplete = false;
                emptyComplete = false;
                reason = "LOADED_EMPTY_MILES_DO_NOT_RECONCILE";
            }
        }
        MetricDto totalMetric = totalComplete
                ? MetricDto.available("TOTAL_MILES", total, "MILE", "EXPLICIT_TRIP_MILEAGE_V3")
                : MetricDto.unavailable("TOTAL_MILES", "MILE", reason);
        MetricDto loadedMetric = totalComplete && loadedComplete
                ? MetricDto.available("LOADED_MILES", loaded, "MILE", "EXPLICIT_TRIP_MILEAGE_V3")
                : MetricDto.unavailable("LOADED_MILES", "MILE", reason);
        MetricDto emptyMetric = totalComplete && emptyComplete
                ? MetricDto.available("EMPTY_MILES", empty, "MILE", "EXPLICIT_TRIP_MILEAGE_V3")
                : MetricDto.unavailable("EMPTY_MILES", "MILE", reason);
        return new ProfitabilityMileageMetrics(
                totalMetric,
                loadedMetric,
                emptyMetric,
                ratio("REVENUE_PER_MILE", revenue, totalMetric.value(), reason),
                ratio("COST_PER_MILE", cost, totalMetric.value(), reason),
                ratio("BREAK_EVEN_LOADED_RATE", cost, loadedMetric.value(), reason));
    }

    private ProfitabilityMileageMetrics unavailableMileage(String reason) {
        return new ProfitabilityMileageMetrics(
                MetricDto.unavailable("TOTAL_MILES", "MILE", reason),
                MetricDto.unavailable("LOADED_MILES", "MILE", reason),
                MetricDto.unavailable("EMPTY_MILES", "MILE", reason),
                MetricDto.unavailable("REVENUE_PER_MILE", "CURRENCY_PER_MILE", reason),
                MetricDto.unavailable("COST_PER_MILE", "CURRENCY_PER_MILE", reason),
                MetricDto.unavailable("BREAK_EVEN_LOADED_RATE", "CURRENCY_PER_MILE", reason));
    }

    private MetricDto ratio(String code, BigDecimal numerator, BigDecimal denominator, String reason) {
        if (denominator == null) {
            return MetricDto.unavailable(code, "CURRENCY_PER_MILE", reason);
        }
        if (denominator.signum() == 0) {
            return MetricDto.unavailable(code, "CURRENCY_PER_MILE", "ZERO_MILE_DENOMINATOR");
        }
        return MetricDto.available(
                code,
                rounding.divide(numerator, denominator, 4, FinancialRoundingPolicy.Boundary.REPORT),
                "CURRENCY_PER_MILE",
                numerator,
                denominator,
                "EXPLICIT_TRIP_MILEAGE_V3");
    }

    private MetricDto legacyMargin(MetricDto metric) {
        BigDecimal percent = metric.value() == null
                ? null
                : rounding.divide(
                        metric.numerator().multiply(BigDecimal.valueOf(100)),
                        metric.denominator(),
                        4,
                        FinancialRoundingPolicy.Boundary.REPORT);
        return new MetricDto(
                "MARGIN_PERCENT",
                percent,
                "PERCENT",
                metric.numerator(),
                metric.denominator(),
                metric.availability(),
                metric.basis(),
                metric.reason());
    }

    private BigDecimal money(BigDecimal amount, String currency) {
        return rounding.money(amount, currency, FinancialRoundingPolicy.Boundary.REPORT);
    }

    private boolean nonNegative(BigDecimal amount) {
        return amount != null && amount.signum() >= 0;
    }

    private boolean eligibleCost(ShipmentCost cost) {
        return "APPROVED".equalsIgnoreCase(cost.getStatus()) || "POSTED".equalsIgnoreCase(cost.getStatus());
    }

    private String state(String value) {
        return value == null || value.isBlank() ? "UNKNOWN" : value.trim().toUpperCase(Locale.ROOT);
    }
}
