package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.dto.report.CostBreakdownReport;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.entity.Expense;
import com.company.logicstic.entity.MaintenanceRecord;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.repository.MaintenanceRecordRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approved expenses are the only source of the currency-denominated total.
 * Shipment costs projected from those expenses are derived rows, and
 * maintenance allocation rows are estimates, so neither is added. Maintenance
 * records have no stored currency and are reported outside the total.
 */
@Service
public class CostBreakdownService {

    private final ExpenseRepository expenseRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final FinancialRoundingPolicy rounding;

    @Autowired
    public CostBreakdownService(
            ExpenseRepository expenseRepository,
            MaintenanceRecordRepository maintenanceRecordRepository,
            FinancialRoundingPolicy rounding) {
        this.expenseRepository = expenseRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.rounding = rounding;
    }

    @Transactional(readOnly = true)
    public CostBreakdownReport calculate(LocalDate from, LocalDate to, String reportCurrency, ZoneId zoneId) {
        String currency = CurrencyGuard.normalize(reportCurrency != null ? reportCurrency : "USD");
        ZoneId zone = zoneId != null ? zoneId : ZoneOffset.UTC;
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime endExclusive = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        long days = ChronoUnit.DAYS.between(from, to) + 1;
        // Displayed as an inclusive calendar range; queried as a half-open window
        // of the same day count immediately before the requested period.
        LocalDate previousFromDate = from.minusDays(days);
        LocalDate previousToDate = from.minusDays(1);
        OffsetDateTime previousStart = previousFromDate.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime previousEnd = from.atStartOfDay(zone).toOffsetDateTime();

        List<Expense> currentExpenses = expenseRepository.findApprovedExpenses(null, start, endExclusive);
        CategoryTotals current = totals(currentExpenses, currency);

        CategoryTotals previous;
        boolean previousAvailable = true;
        try {
            previous = totals(expenseRepository.findApprovedExpenses(null, previousStart, previousEnd), currency);
        } catch (CurrencyMismatchException mismatch) {
            previous = CategoryTotals.empty();
            previousAvailable = false;
        }

        List<MaintenanceRecord> maintenance = maintenanceRecordRepository.findByFilters(null, start, endExclusive);
        int maintenanceCount = maintenance.size();

        MetricDto totalCost = maintenanceCount == 0
                ? MetricDto.available("TOTAL_COST", current.total(), currency, "APPROVED_EXPENSES")
                : MetricDto.partial(
                        "TOTAL_COST",
                        current.total(),
                        currency,
                        "APPROVED_EXPENSES",
                        "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED");

        MetricDto maintenanceCost = maintenanceCount == 0
                ? MetricDto.available(
                        "MAINTENANCE_COST",
                        rounding.money(BigDecimal.ZERO, currency, REPORT),
                        currency,
                        "NO_MAINTENANCE_RECORDS_IN_PERIOD")
                : MetricDto.unavailable("MAINTENANCE_COST", currency, "MAINTENANCE_CURRENCY_NOT_STORED");

        Set<String> categories = new TreeSet<>(current.byCategory().keySet());
        categories.addAll(previous.byCategory().keySet());
        List<CostBreakdownReport.CostCategoryItem> items = new ArrayList<>();
        for (String category : categories) {
            BigDecimal currentAmount = current.byCategory().getOrDefault(category, BigDecimal.ZERO);
            BigDecimal previousAmount = previous.byCategory().getOrDefault(category, BigDecimal.ZERO);
            items.add(new CostBreakdownReport.CostCategoryItem(
                    category,
                    MetricDto.available(
                            "CATEGORY_COST",
                            rounding.money(currentAmount, currency, REPORT),
                            currency,
                            "APPROVED_EXPENSES_BY_CATEGORY"),
                    previousAvailable
                            ? MetricDto.available(
                                    "CATEGORY_COST_PREVIOUS",
                                    rounding.money(previousAmount, currency, REPORT),
                                    currency,
                                    "APPROVED_EXPENSES_BY_CATEGORY_PREVIOUS_PERIOD")
                            : MetricDto.unavailable(
                                    "CATEGORY_COST_PREVIOUS", currency, "PREVIOUS_PERIOD_CURRENCY_MISMATCH"),
                    shareMetric(currentAmount, current.total(), currency, maintenanceCount > 0),
                    current.counts().getOrDefault(category, 0),
                    previousAvailable ? previous.counts().getOrDefault(category, 0) : 0));
        }
        items.sort(Comparator.comparing((CostBreakdownReport.CostCategoryItem item) ->
                        item.currentTotal().value())
                .reversed()
                .thenComparing(CostBreakdownReport.CostCategoryItem::category));

        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("approvedExpenseRowsCurrentPeriod", currentExpenses.size());
        rows.put("approvedExpenseRowsPreviousPeriod", previousAvailable ? previous.rowCount() : 0);
        rows.put("maintenanceRecordRowsCurrentPeriod", maintenanceCount);
        rows.put("ambiguousTruckLinkRowsCurrentPeriod", current.ambiguousTruckLinks());

        List<String> unavailableMetrics = new ArrayList<>();
        if (maintenanceCount > 0) {
            unavailableMetrics.add("MAINTENANCE_COST");
        }
        List<String> limitations = new ArrayList<>(List.of(
                "SHIPMENT_COSTS_EXCLUDED_AS_DERIVED_FROM_APPROVED_EXPENSES",
                "ALLOCATION_COSTS_EXCLUDED_AS_ESTIMATES",
                "CATEGORY_IS_THE_NORMALIZED_EXPENSE_CATEGORY_VALUE"));
        if (maintenanceCount > 0) {
            limitations.add("MAINTENANCE_RECORDS_OUTSIDE_CURRENCY_TOTAL");
        }
        if (!previousAvailable) {
            limitations.add("PREVIOUS_PERIOD_CURRENCY_MISMATCH");
        }

        return new CostBreakdownReport(
                currency,
                new ReportPeriodDto(from.toString(), to.toString()),
                new ReportPeriodDto(previousFromDate.toString(), previousToDate.toString()),
                totalCost,
                maintenanceCost,
                maintenanceCount,
                current.ambiguousTruckLinks(),
                items,
                new ReportCompleteness(rows, unavailableMetrics, limitations));
    }

    private MetricDto shareMetric(BigDecimal amount, BigDecimal total, String currency, boolean partial) {
        if (total.signum() <= 0) {
            return MetricDto.unavailable("COST_CATEGORY_SHARE", "PERCENT", "ZERO_TOTAL_COST");
        }
        BigDecimal share = rounding.divide(amount.multiply(BigDecimal.valueOf(100L)), total, 2, REPORT);
        if (partial) {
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

    private CategoryTotals totals(List<Expense> expenses, String currency) {
        BigDecimal total = BigDecimal.ZERO;
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        int ambiguousTruckLinks = 0;
        for (Expense expense : expenses) {
            if (expense.getAmountAmount() == null) {
                continue;
            }
            CurrencyGuard.requireSameCurrency(currency, expense.getAmountCurrency());
            String category = normalizeCategory(expense.getCategory());
            total = total.add(expense.getAmountAmount());
            byCategory.merge(category, expense.getAmountAmount(), BigDecimal::add);
            counts.merge(category, 1, Integer::sum);
            if (expense.getTruck() != null
                    && expense.getTruckExpenseTruck() != null
                    && !expense.getTruck()
                            .getId()
                            .equals(expense.getTruckExpenseTruck().getId())) {
                ambiguousTruckLinks++;
            }
        }
        return new CategoryTotals(
                rounding.money(total, currency, REPORT), byCategory, counts, expenses.size(), ambiguousTruckLinks);
    }

    private String normalizeCategory(String category) {
        return category == null || category.isBlank()
                ? "UNCATEGORIZED"
                : category.trim().toUpperCase(Locale.ROOT);
    }

    private record CategoryTotals(
            BigDecimal total,
            Map<String, BigDecimal> byCategory,
            Map<String, Integer> counts,
            int rowCount,
            int ambiguousTruckLinks) {
        static CategoryTotals empty() {
            return new CategoryTotals(BigDecimal.ZERO, Map.of(), Map.of(), 0, 0);
        }
    }
}
