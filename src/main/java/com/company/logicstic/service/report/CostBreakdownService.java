package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.dto.report.CostBreakdownReport;
import com.company.logicstic.dto.report.CostBreakdownReport.CostCategoryItem;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.repository.MaintenanceRecordRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approved expenses are the only source of the currency-denominated total.
 * Shipment costs projected from those expenses are derived rows, and
 * maintenance allocation rows are estimates, so neither is added. Maintenance
 * records have no stored currency and are reported outside the total.
 */
@Service
@RequiredArgsConstructor
public class CostBreakdownService {

    private final ExpenseRepository expenseRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final FinancialRoundingPolicy rounding;

    @Transactional(readOnly = true)
    public CostBreakdownReport calculate(LocalDate from, LocalDate to, String reportCurrency, ZoneId zoneId) {
        String currency = CurrencyGuard.normalize(reportCurrency != null ? reportCurrency : "USD");
        ReportPeriod period = new ReportPeriod(from, to, zoneId);
        ReportPeriod previousPeriod = period.previous();

        ExpenseTotals current = approvedExpenses(period, currency);
        ExpenseTotals previous = previousExpenses(previousPeriod, currency);
        int maintenanceRecords = maintenanceRecordRepository
                .findByFilters(null, period.start(), period.endExclusive())
                .size();

        BigDecimal total = rounding.money(current.getTotal(), currency, REPORT);
        return new CostBreakdownReport(
                currency,
                period.view(),
                previousPeriod.view(),
                totalCost(total, currency, maintenanceRecords > 0),
                maintenanceCost(currency, maintenanceRecords > 0),
                maintenanceRecords,
                current.getAmbiguousTruckLinks(),
                categories(current, previous, total, currency, maintenanceRecords > 0),
                completeness(current, previous, maintenanceRecords));
    }

    private ExpenseTotals approvedExpenses(ReportPeriod period, String currency) {
        return new ExpenseTotals(
                expenseRepository.findApprovedExpenses(null, period.start(), period.endExclusive()), currency);
    }

    /** Null when the expenses of the previous period are in another currency: the report then goes without them. */
    private ExpenseTotals previousExpenses(ReportPeriod previousPeriod, String currency) {
        try {
            return approvedExpenses(previousPeriod, currency);
        } catch (CurrencyMismatchException mismatch) {
            return null;
        }
    }

    private static MetricDto totalCost(BigDecimal total, String currency, boolean hasMaintenance) {
        return hasMaintenance
                ? MetricDto.partial(
                        "TOTAL_COST",
                        total,
                        currency,
                        "APPROVED_EXPENSES",
                        "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED")
                : MetricDto.available("TOTAL_COST", total, currency, "APPROVED_EXPENSES");
    }

    private MetricDto maintenanceCost(String currency, boolean hasMaintenance) {
        return hasMaintenance
                ? MetricDto.unavailable("MAINTENANCE_COST", currency, "MAINTENANCE_CURRENCY_NOT_STORED")
                : MetricDto.available(
                        "MAINTENANCE_COST",
                        rounding.money(BigDecimal.ZERO, currency, REPORT),
                        currency,
                        "NO_MAINTENANCE_RECORDS_IN_PERIOD");
    }

    /** The categories of both periods, the most expensive now first. */
    private List<CostCategoryItem> categories(
            ExpenseTotals current, ExpenseTotals previous, BigDecimal total, String currency, boolean hasMaintenance) {
        Set<String> names = new TreeSet<>(current.categories());
        if (previous != null) {
            names.addAll(previous.categories());
        }
        List<CostCategoryItem> items = new ArrayList<>();
        for (String category : names) {
            items.add(new CostCategoryItem(
                    category,
                    MetricDto.available(
                            "CATEGORY_COST",
                            rounding.money(current.amount(category), currency, REPORT),
                            currency,
                            "APPROVED_EXPENSES_BY_CATEGORY"),
                    previous == null
                            ? MetricDto.unavailable(
                                    "CATEGORY_COST_PREVIOUS", currency, "PREVIOUS_PERIOD_CURRENCY_MISMATCH")
                            : MetricDto.available(
                                    "CATEGORY_COST_PREVIOUS",
                                    rounding.money(previous.amount(category), currency, REPORT),
                                    currency,
                                    "APPROVED_EXPENSES_BY_CATEGORY_PREVIOUS_PERIOD"),
                    share(current.amount(category), total, hasMaintenance),
                    current.count(category),
                    previous == null ? 0 : previous.count(category)));
        }
        items.sort(Comparator.comparing(
                        (CostCategoryItem item) -> item.currentTotal().value())
                .reversed()
                .thenComparing(CostCategoryItem::category));
        return items;
    }

    private MetricDto share(BigDecimal amount, BigDecimal total, boolean hasMaintenance) {
        if (total.signum() <= 0) {
            return MetricDto.unavailable("COST_CATEGORY_SHARE", "PERCENT", "ZERO_TOTAL_COST");
        }
        BigDecimal share = rounding.divide(amount.multiply(BigDecimal.valueOf(100L)), total, 2, REPORT);
        if (hasMaintenance) {
            return MetricDto.partial(
                    "COST_CATEGORY_SHARE",
                    share,
                    "PERCENT",
                    amount,
                    total,
                    "APPROVED_EXPENSES_BY_CATEGORY",
                    "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED");
        }
        return MetricDto.available(
                "COST_CATEGORY_SHARE", share, "PERCENT", amount, total, "APPROVED_EXPENSES_BY_CATEGORY");
    }

    private static ReportCompleteness completeness(
            ExpenseTotals current, ExpenseTotals previous, int maintenanceRecords) {
        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("approvedExpenseRowsCurrentPeriod", current.getRows());
        rows.put("approvedExpenseRowsPreviousPeriod", previous == null ? 0 : previous.getRows());
        rows.put("maintenanceRecordRowsCurrentPeriod", maintenanceRecords);
        rows.put("ambiguousTruckLinkRowsCurrentPeriod", current.getAmbiguousTruckLinks());

        List<String> limitations = new ArrayList<>(List.of(
                "SHIPMENT_COSTS_EXCLUDED_AS_DERIVED_FROM_APPROVED_EXPENSES",
                "ALLOCATION_COSTS_EXCLUDED_AS_ESTIMATES",
                "CATEGORY_IS_THE_NORMALIZED_EXPENSE_CATEGORY_VALUE"));
        if (maintenanceRecords > 0) {
            limitations.add("MAINTENANCE_RECORDS_OUTSIDE_CURRENCY_TOTAL");
        }
        if (previous == null) {
            limitations.add("PREVIOUS_PERIOD_CURRENCY_MISMATCH");
        }
        return new ReportCompleteness(
                rows, maintenanceRecords > 0 ? List.of("MAINTENANCE_COST") : List.of(), limitations);
    }
}
