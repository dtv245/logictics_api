package com.company.logicstic.service.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.dto.report.CostBreakdownReport;
import com.company.logicstic.dto.report.CostBreakdownReport.CostCategoryItem;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.entity.Expense;
import com.company.logicstic.entity.MaintenanceRecord;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.repository.MaintenanceRecordRepository;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CostBreakdownServiceTest {

    private static final OffsetDateTime PREVIOUS_START = OffsetDateTime.parse("2026-05-22T00:00Z");
    private static final OffsetDateTime START = OffsetDateTime.parse("2026-06-01T00:00Z");
    private static final OffsetDateTime END = OffsetDateTime.parse("2026-06-11T00:00Z");

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private MaintenanceRecordRepository maintenanceRecordRepository;

    @Spy
    private FinancialRoundingPolicy rounding = TestRoundingPolicies.standard();

    @InjectMocks
    private CostBreakdownService service;

    @Test
    void categoriesAreComparedWithTheSameNumberOfDaysBefore() {
        when(expenseRepository.findApprovedExpenses(null, START, END))
                .thenReturn(List.of(
                        expense("fuel", "60", "USD"), expense(" FUEL ", "15", "USD"), expense(null, "25", "USD")));
        when(expenseRepository.findApprovedExpenses(null, PREVIOUS_START, START))
                .thenReturn(List.of(expense("TOLL", "10", "USD"), expense("FUEL", "40", "USD")));

        CostBreakdownReport report = report();

        assertThat(report.previousPeriod()).isEqualTo(new ReportPeriodDto("2026-05-22", "2026-05-31"));
        assertThat(report.totalCost().value()).isEqualByComparingTo("100");
        assertThat(report.categories())
                .extracting(
                        CostCategoryItem::category,
                        item -> item.currentTotal().value().intValue(),
                        item -> item.previousTotal().value().intValue(),
                        item -> item.shareOfTotal().value().intValue())
                .containsExactly(tuple("FUEL", 75, 40, 75), tuple("UNCATEGORIZED", 25, 0, 25), tuple("TOLL", 0, 10, 0));
    }

    @Test
    void aPreviousPeriodInAnotherCurrencyIsLeftOut() {
        when(expenseRepository.findApprovedExpenses(null, START, END))
                .thenReturn(List.of(expense("FUEL", "60", "USD")));
        when(expenseRepository.findApprovedExpenses(null, PREVIOUS_START, START))
                .thenReturn(List.of(expense("TOLL", "10", "VND")));

        CostBreakdownReport report = report();

        assertThat(report.categories()).extracting(CostCategoryItem::category).containsExactly("FUEL");
        assertThat(report.categories().getFirst().previousTotal().availability())
                .isEqualTo(MetricAvailability.UNAVAILABLE);
        assertThat(report.completeness().limitations()).contains("PREVIOUS_PERIOD_CURRENCY_MISMATCH");
    }

    @Test
    void maintenanceIsCountedButNotAddedToTheTotal() {
        when(expenseRepository.findApprovedExpenses(any(), any(), any())).thenReturn(List.of());
        when(maintenanceRecordRepository.findByFilters(null, START, END)).thenReturn(List.of(new MaintenanceRecord()));

        CostBreakdownReport report = report();

        assertThat(report.maintenanceRecordCount()).isEqualTo(1);
        assertThat(report.totalCost().availability()).isEqualTo(MetricAvailability.PARTIAL);
        assertThat(report.maintenanceCost().availability()).isEqualTo(MetricAvailability.UNAVAILABLE);
    }

    private CostBreakdownReport report() {
        return service.calculate(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 10), "USD", ZoneOffset.UTC);
    }

    private static Expense expense(String category, String amount, String currency) {
        Expense expense = new Expense();
        expense.setCategory(category);
        expense.setAmountAmount(new BigDecimal(amount));
        expense.setAmountCurrency(currency);
        return expense;
    }
}
