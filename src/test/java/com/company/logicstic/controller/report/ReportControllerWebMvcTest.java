package com.company.logicstic.controller.report;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.domain.fleet.FleetHistory;
import com.company.logicstic.dto.report.CostBreakdownReport;
import com.company.logicstic.dto.report.CustomerConcentrationReport;
import com.company.logicstic.dto.report.DriverRankingItem;
import com.company.logicstic.dto.report.DriverRankingReport;
import com.company.logicstic.dto.report.DriverRankingWeights;
import com.company.logicstic.dto.report.ExecutiveSummaryReport;
import com.company.logicstic.dto.report.ExpenseSummaryReport;
import com.company.logicstic.dto.report.MaintenanceSummaryReport;
import com.company.logicstic.dto.report.MonthlyMileageSummary;
import com.company.logicstic.dto.report.OtdReport;
import com.company.logicstic.dto.report.ReceivablesAgingReport;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.calculation.DriverRankingService;
import com.company.logicstic.service.calculation.OperatingCostCalculator;
import com.company.logicstic.service.calculation.OperationsMetricsService;
import com.company.logicstic.service.calculation.RevenueCalculator;
import com.company.logicstic.service.calculation.TransitTimeCalculator;
import com.company.logicstic.service.fleet.FleetHistoryService;
import com.company.logicstic.service.profitability.ProfitabilityService;
import com.company.logicstic.service.report.CostBreakdownService;
import com.company.logicstic.service.report.CustomerConcentrationService;
import com.company.logicstic.service.report.ExecutiveSummaryService;
import com.company.logicstic.service.report.MonthlyMileageService;
import com.company.logicstic.service.report.ReceivablesAgingService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class ReportControllerWebMvcTest {

    private MockMvc mockMvc;

    @Mock
    private RevenueCalculator revenueCalculator;

    @Mock
    private TransitTimeCalculator transitTimeCalculator;

    @Mock
    private OperationsMetricsService operationsMetricsService;

    @Mock
    private OperatingCostCalculator operatingCostCalculator;

    @Mock
    private ProfitabilityService profitabilityService;

    @Mock
    private FleetHistoryService fleetHistory;

    @Mock
    private DriverRankingService driverRankingService;

    @Mock
    private ExecutiveSummaryService executiveSummaryService;

    @Mock
    private CostBreakdownService costBreakdownService;

    @Mock
    private CustomerConcentrationService customerConcentrationService;

    @Mock
    private ReceivablesAgingService receivablesAgingService;

    @Mock
    private MonthlyMileageService monthlyMileageService;

    @BeforeEach
    void setUp() {
        Mockito.lenient()
                .when(monthlyMileageService.calculate(any(), any()))
                .thenReturn(new MonthlyMileageSummary(
                        null,
                        null,
                        null,
                        0,
                        0,
                        MetricAvailability.UNAVAILABLE,
                        "NO_COMPLETED_TRIPS_IN_PERIOD",
                        "TRIPS_COMPLETED_AT_IN_PERIOD"));
        ReportController controller = new ReportController(
                revenueCalculator,
                transitTimeCalculator,
                operationsMetricsService,
                operatingCostCalculator,
                profitabilityService,
                fleetHistory,
                driverRankingService,
                executiveSummaryService,
                costBreakdownService,
                customerConcentrationService,
                receivablesAgingService,
                monthlyMileageService,
                ZoneId.of("Asia/Ho_Chi_Minh"));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/reports/operations/on-time-delivery with valid YYYY-MM-DD returns 200")
    void testOtdValidDate() throws Exception {
        OtdReport report = new OtdReport(10, 9, new BigDecimal("90.00"), new BigDecimal("15.00"));
        when(operationsMetricsService.calculateOtd(eq(LocalDate.of(2026, 9, 16)), eq(LocalDate.of(2026, 10, 16))))
                .thenReturn(report);

        mockMvc.perform(get("/api/reports/operations/on-time-delivery")
                        .param("from", "2026-09-16")
                        .param("to", "2026-10-16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.otdPercentage").value(90.00));
    }

    @Test
    @DisplayName("GET /api/reports/expenses with valid YYYY-MM-DD returns 200")
    void testExpensesValidDate() throws Exception {
        ExpenseSummaryReport report = new ExpenseSummaryReport(
                new BigDecimal("1500.00"), "USD", Map.of("FUEL", new BigDecimal("1500.00")), 5);
        when(operatingCostCalculator.calculateApprovedExpenses(
                        eq(LocalDate.of(2026, 9, 16)), eq(LocalDate.of(2026, 10, 16)), eq("USD")))
                .thenReturn(report);

        mockMvc.perform(get("/api/reports/expenses")
                        .param("from", "2026-09-16")
                        .param("to", "2026-10-16")
                        .param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.totalApprovedAmount").value(1500.00));
    }

    @Test
    @DisplayName("GET /api/reports/drivers/ranking with valid parameters returns 200")
    void testDriverRankingValid() throws Exception {
        DriverRankingItem item = new DriverRankingItem(
                "d-1",
                "Alice",
                null,
                1,
                new BigDecimal("95.5"),
                10,
                new BigDecimal("2500.0"),
                new BigDecimal("98.0"),
                new BigDecimal("8000.00"),
                new BigDecimal("2400.00"),
                new BigDecimal("3.20"),
                0,
                MetricDto.available("DRIVER_SCORE", new BigDecimal("95.5"), "POINT", "ON_TIME_MILES_REVENUE_V1"),
                false);
        DriverRankingReport report = new DriverRankingReport(
                new ReportPeriodDto("2026-09-16", "2026-10-16"),
                "USD",
                "score",
                List.of(item),
                DriverRankingWeights.DEFAULT,
                false);
        when(driverRankingService.getRanking(
                        eq(LocalDate.of(2026, 9, 16)), eq(LocalDate.of(2026, 10, 16)), eq("USD"), eq("score"), eq(5)))
                .thenReturn(report);

        mockMvc.perform(get("/api/reports/drivers/ranking")
                        .param("from", "2026-09-16")
                        .param("to", "2026-10-16")
                        .param("currency", "USD")
                        .param("sortBy", "score")
                        .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.drivers[0].driverName").value("Alice"))
                .andExpect(jsonPath("$.data.drivers[0].rank").value(1))
                .andExpect(jsonPath("$.data.weights.onTimeWeight").value(0.4));
    }

    @Test
    @DisplayName("Invalid date format returns 400 MALFORMED_REQUEST with parameter, value, and expectedType")
    void testInvalidDateFormatReturns400() throws Exception {
        mockMvc.perform(get("/api/reports/operations/on-time-delivery")
                        .param("from", "invalid-date-string")
                        .param("to", "2026-10-16"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Request parameter 'from' with value 'invalid-date-string' is invalid; expected type 'LocalDate'"))
                .andExpect(jsonPath("$.errors[0].field").value("from"))
                .andExpect(jsonPath("$.errors[0].code").value("TYPE_MISMATCH"))
                .andExpect(jsonPath("$.errors[0].params.expectedType").value("LocalDate"));
    }

    @Test
    @DisplayName("Invalid date range (from > to) returns 400 INVALID_REPORT_PERIOD")
    void testInvalidDateRangeReturns400() throws Exception {
        mockMvc.perform(get("/api/reports/operations/on-time-delivery")
                        .param("from", "2026-10-20")
                        .param("to", "2026-10-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_PERIOD"))
                .andExpect(jsonPath("$.message").value("'from' date must be before or equal to 'to' date"))
                .andExpect(jsonPath("$.errors[0].field").value("from"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_RANGE"));
    }

    @Test
    @DisplayName("Lane and truck profitability pass their optional period on")
    void testProfitabilityPeriod() throws Exception {
        LocalDate from = LocalDate.of(2026, 9, 16);
        LocalDate to = LocalDate.of(2026, 10, 16);

        for (String path : List.of("by-lane", "by-truck")) {
            mockMvc.perform(get("/api/reports/profitability/" + path)
                            .param("from", "2026-09-16")
                            .param("to", "2026-10-16"))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/reports/profitability/" + path)).andExpect(status().isOk());
        }

        verify(profitabilityService).getLaneProfitabilityReports(from, to);
        verify(profitabilityService).getLaneProfitabilityReports(null, null);
        verify(profitabilityService).getTruckProfitabilityReports(from, to);
        verify(profitabilityService).getTruckProfitabilityReports(null, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"by-lane", "by-truck"})
    @DisplayName("Lane and truck profitability refuse a period that ends before it starts")
    void testProfitabilityInvalidPeriodReturns400(String path) throws Exception {
        mockMvc.perform(get("/api/reports/profitability/" + path)
                        .param("from", "2026-10-20")
                        .param("to", "2026-10-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_PERIOD"));
        verifyNoInteractions(profitabilityService);
    }

    @Test
    @DisplayName("GET /api/reports/financials/monthly returns 200 with zero amounts when no data exists")
    void testMonthlyFinancialsEmptyReturns200() throws Exception {
        when(revenueCalculator.calculateRevenueForPeriod(any(), any(), eq("USD")))
                .thenReturn(BigDecimal.ZERO);
        when(operatingCostCalculator.calculateApprovedExpenses(
                        any(OffsetDateTime.class), any(OffsetDateTime.class), eq("USD")))
                .thenReturn(new ExpenseSummaryReport(BigDecimal.ZERO, "USD", Map.of(), 0));
        when(operatingCostCalculator.calculateMaintenance(
                        any(OffsetDateTime.class), any(OffsetDateTime.class), isNull(), eq("USD")))
                .thenReturn(new MaintenanceSummaryReport(
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        null,
                        0,
                        MetricAvailability.PARTIAL,
                        "MAINTENANCE_CURRENCY_NOT_STORED_IN_LEGACY_SCHEMA"));

        mockMvc.perform(get("/api/reports/financials/monthly")
                        .param("year", "2026")
                        .param("month", "6")
                        .param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.year").value(2026))
                .andExpect(jsonPath("$.data.month").value(6))
                .andExpect(jsonPath("$.data.totalRevenue").value(0))
                .andExpect(jsonPath("$.data.approvedExpenses").value(0))
                .andExpect(jsonPath("$.data.maintenanceCost").value(0))
                .andExpect(jsonPath("$.data.mileage.availability").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.mileage.reason").value("NO_COMPLETED_TRIPS_IN_PERIOD"))
                // BE-03: the contract is one summary object, never a points[] series.
                .andExpect(jsonPath("$.data.points").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/reports/financials/monthly defaults to USD and keeps the documented summary shape")
    void testMonthlyFinancialsDefaultsToUsd() throws Exception {
        when(revenueCalculator.calculateRevenueForPeriod(any(), any(), eq("USD")))
                .thenReturn(new BigDecimal("1200.00"));
        when(operatingCostCalculator.calculateApprovedExpenses(
                        any(OffsetDateTime.class), any(OffsetDateTime.class), eq("USD")))
                .thenReturn(new ExpenseSummaryReport(
                        new BigDecimal("400.00"), "USD", Map.of("FUEL", new BigDecimal("400.00")), 2));
        when(operatingCostCalculator.calculateMaintenance(
                        any(OffsetDateTime.class), any(OffsetDateTime.class), isNull(), eq("USD")))
                .thenReturn(new MaintenanceSummaryReport(
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        null,
                        0,
                        MetricAvailability.PARTIAL,
                        "MAINTENANCE_CURRENCY_NOT_STORED_IN_LEGACY_SCHEMA"));

        mockMvc.perform(get("/api/reports/financials/monthly")
                        .param("year", "2026")
                        .param("month", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currency").value("USD"))
                .andExpect(jsonPath("$.data.knownOperatingCostAvailability").value("PARTIAL"))
                .andExpect(jsonPath("$.data.points").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/reports/financials/monthly rejects month outside 1..12 before calculators run")
    void testMonthlyInvalidMonthReturns400() throws Exception {
        mockMvc.perform(get("/api/reports/financials/monthly")
                        .param("year", "2026")
                        .param("month", "13"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_PERIOD"))
                .andExpect(jsonPath("$.errors[0].field").value("month"));
    }

    @Test
    @DisplayName("GET /api/reports/financials/monthly rejects year outside 1..9999 before calculators run")
    void testMonthlyInvalidYearReturns400() throws Exception {
        mockMvc.perform(get("/api/reports/financials/monthly")
                        .param("year", "0")
                        .param("month", "6"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_PERIOD"))
                .andExpect(jsonPath("$.errors[0].field").value("year"));
    }

    @Test
    @DisplayName("GET /api/reports/fleet/health returns the scoped FleetHistory.Report shape")
    void testFleetHealthReturnsScopedReport() throws Exception {
        UUID policyId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        var period = new FleetHistory.Period(
                Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-02T00:00:00Z"), "Asia/Ho_Chi_Minh");
        var report = new FleetHistory.Report(
                policyId,
                "FLEET_REPORTING_V1",
                1,
                "FLEET_REPORTING_V1",
                1,
                period,
                List.of(truckId),
                List.of(),
                MetricDto.unavailable("UTILIZATION", "ratio", "NO_AVAILABILITY_HISTORY"),
                MetricDto.unavailable("LOADED_MILES_PERCENT", "ratio", "NO_ODOMETER_SOURCE"),
                MetricDto.unavailable("DEADHEAD_PERCENT", "ratio", "NO_ODOMETER_SOURCE"),
                List.of(MetricDto.unavailable("UNPLANNED_DOWNTIME_PERCENT", "ratio", "NO_DOWNTIME_INTERVALS")),
                Instant.parse("2026-10-02T01:00:00Z"));
        when(fleetHistory.report(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(report);

        mockMvc.perform(get("/api/reports/fleet/health")
                        .param("policyId", policyId.toString())
                        .param("truckIds", truckId.toString())
                        .param("firstDate", "2026-10-01")
                        .param("exclusiveLastDate", "2026-10-02")
                        .param("businessZoneId", "Asia/Ho_Chi_Minh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(policyId.toString()))
                .andExpect(jsonPath("$.data.truckIds[0]").value(truckId.toString()))
                .andExpect(jsonPath("$.data.period.businessZoneId").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.data.health[0].availability").value("UNAVAILABLE"));
    }

    @Test
    @DisplayName("GET /api/reports/fleet/health requires policyId and truckIds")
    void testFleetHealthRequiresBothScopeParameters() throws Exception {
        UUID policyId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        mockMvc.perform(get("/api/reports/fleet/health").param("policyId", policyId.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_REQUEST_PARAMETER"))
                .andExpect(jsonPath("$.errors[0].field").value("truckIds"));

        mockMvc.perform(get("/api/reports/fleet/health").param("truckIds", truckId.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_REQUEST_PARAMETER"))
                .andExpect(jsonPath("$.errors[0].field").value("policyId"));
    }

    @Test
    @DisplayName("GET /api/reports/executive-summary returns verified KPIs and explicit unavailable metrics")
    void testExecutiveSummaryShape() throws Exception {
        var report = new ExecutiveSummaryReport(
                new ReportPeriodDto("2026-10-01", "2026-10-31"),
                OffsetDateTime.parse("2026-11-01T00:00:00Z"),
                MetricDto.available("FLEET_SIZE", new BigDecimal("2"), "VEHICLES", "TRUCK_TABLE_ALL_STATUSES"),
                MetricDto.available("ACTIVE_CUSTOMERS", new BigDecimal("10"), "CUSTOMERS", "CUSTOMER_STATUS_ACTIVE"),
                MetricDto.available(
                        "ON_TIME_DELIVERY_PCT",
                        new BigDecimal("90.00"),
                        "PERCENT",
                        new BigDecimal("9"),
                        new BigDecimal("10"),
                        "DELIVERED_LOADS_WITH_REQUESTED_DELIVERY_DATE"),
                MetricDto.available(
                        "TRUCKS_WITH_LOADS_PCT",
                        new BigDecimal("50.00"),
                        "PERCENT",
                        BigDecimal.ONE,
                        new BigDecimal("2"),
                        "DISPATCHED_TRIPS_IN_PERIOD_OVER_ALL_TRUCKS"),
                MetricDto.unavailable("LOADED_MILES_PCT", "PERCENT", "NO_COMPLETED_TRIPS_IN_PERIOD"),
                MetricDto.unavailable("FLEET_UTILIZATION_PCT", "PERCENT", "NO_VEHICLE_AVAILABILITY_HISTORY"),
                MetricDto.unavailable("DIFOT_PCT", "PERCENT", "DIFOT_NOT_DEFINED_IN_SYSTEM"),
                new ReportCompleteness(
                        Map.of("trucks", 2),
                        List.of("FLEET_UTILIZATION_PCT"),
                        List.of("FLEET_UTILIZATION_REQUIRES_A_VEHICLE_AVAILABILITY_HISTORY")));
        when(executiveSummaryService.calculate(any(), any(), any())).thenReturn(report);

        mockMvc.perform(get("/api/reports/executive-summary")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fleetSize.value").value(2))
                .andExpect(jsonPath("$.data.fleetSize.availability").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.fleetUtilizationPct.availability").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.fleetUtilizationPct.reason").value("NO_VEHICLE_AVAILABILITY_HISTORY"))
                .andExpect(
                        jsonPath("$.data.completeness.sourceRowCounts.trucks").value(2));
    }

    @Test
    @DisplayName("GET /api/reports/costs/by-category exposes approved-expense totals without derived cost rows")
    void testCostBreakdownShape() throws Exception {
        var report = new CostBreakdownReport(
                "USD",
                new ReportPeriodDto("2026-10-01", "2026-10-31"),
                new ReportPeriodDto("2026-09-01", "2026-09-30"),
                MetricDto.partial(
                        "TOTAL_COST",
                        new BigDecimal("150.00"),
                        "USD",
                        "APPROVED_EXPENSES",
                        "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED"),
                MetricDto.unavailable("MAINTENANCE_COST", "USD", "MAINTENANCE_CURRENCY_NOT_STORED"),
                1,
                0,
                List.of(new CostBreakdownReport.CostCategoryItem(
                        "FUEL",
                        MetricDto.available(
                                "CATEGORY_COST", new BigDecimal("100.00"), "USD", "APPROVED_EXPENSES_BY_CATEGORY"),
                        MetricDto.available(
                                "CATEGORY_COST_PREVIOUS",
                                new BigDecimal("80.00"),
                                "USD",
                                "APPROVED_EXPENSES_BY_CATEGORY_PREVIOUS_PERIOD"),
                        MetricDto.partial(
                                "COST_CATEGORY_SHARE",
                                new BigDecimal("66.67"),
                                "PERCENT",
                                new BigDecimal("100.00"),
                                new BigDecimal("150.00"),
                                "APPROVED_EXPENSES_BY_CATEGORY",
                                "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED"),
                        2,
                        1)),
                new ReportCompleteness(
                        Map.of("approvedExpenseRowsCurrentPeriod", 3),
                        List.of("MAINTENANCE_COST"),
                        List.of("SHIPMENT_COSTS_EXCLUDED_AS_DERIVED_FROM_APPROVED_EXPENSES")));
        when(costBreakdownService.calculate(any(), any(), any(), any())).thenReturn(report);

        mockMvc.perform(get("/api/reports/costs/by-category")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCost.value").value(150.00))
                .andExpect(jsonPath("$.data.categories[0].category").value("FUEL"))
                .andExpect(jsonPath("$.data.categories[0].currentRowCount").value(2))
                .andExpect(jsonPath("$.data.maintenanceCost.availability").value("UNAVAILABLE"));
    }

    @Test
    @DisplayName("GET /api/reports/customers/concentration returns full-dataset concentration")
    void testCustomerConcentrationShape() throws Exception {
        UUID customerId = UUID.randomUUID();
        var report = new CustomerConcentrationReport(
                "USD",
                new ReportPeriodDto("2026-10-01", "2026-10-31"),
                MetricDto.available(
                        "TOTAL_REVENUE", new BigDecimal("1700.00"), "USD", "ATTRIBUTED_PLUS_UNLINKED_INVOICE_REVENUE"),
                MetricDto.available(
                        "ATTRIBUTED_REVENUE",
                        new BigDecimal("1500.00"),
                        "USD",
                        "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_WITH_CUSTOMER_LINK"),
                MetricDto.available("UNLINKED_REVENUE", new BigDecimal("200.00"), "USD", "INVOICES_WITHOUT_CUSTOMER"),
                MetricDto.available(
                        "TOP_1_SHARE",
                        new BigDecimal("66.67"),
                        "PERCENT",
                        new BigDecimal("1000.00"),
                        new BigDecimal("1500.00"),
                        "ATTRIBUTED_REVENUE_FULL_DATASET"),
                MetricDto.available(
                        "TOP_3_SHARE",
                        new BigDecimal("100.00"),
                        "PERCENT",
                        new BigDecimal("1500.00"),
                        new BigDecimal("1500.00"),
                        "ATTRIBUTED_REVENUE_FULL_DATASET"),
                MetricDto.available(
                        "TOP_5_SHARE",
                        new BigDecimal("100.00"),
                        "PERCENT",
                        new BigDecimal("1500.00"),
                        new BigDecimal("1500.00"),
                        "ATTRIBUTED_REVENUE_FULL_DATASET"),
                MetricDto.available(
                        "HHI",
                        new BigDecimal("5555.56"),
                        "INDEX_0_TO_10000",
                        null,
                        null,
                        "ATTRIBUTED_REVENUE_FULL_DATASET"),
                2,
                2,
                0,
                1,
                10,
                List.of(new CustomerConcentrationReport.CustomerConcentrationRow(
                        customerId,
                        "Acme",
                        MetricDto.available(
                                "CUSTOMER_REVENUE",
                                new BigDecimal("1000.00"),
                                "USD",
                                "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_BY_INVOICE_CREATED_AT"),
                        MetricDto.available(
                                "CUSTOMER_REVENUE_SHARE",
                                new BigDecimal("66.67"),
                                "PERCENT",
                                new BigDecimal("1000.00"),
                                new BigDecimal("1500.00"),
                                "ATTRIBUTED_REVENUE"),
                        1)),
                new ReportCompleteness(
                        Map.of("customersWithRevenue", 2),
                        List.of("GROSS_MARGIN_PERCENT"),
                        List.of("SHARES_AND_HHI_USE_ATTRIBUTED_REVENUE_ONLY")));
        when(customerConcentrationService.calculate(any(), any(), any(), eq(10), any()))
                .thenReturn(report);

        mockMvc.perform(get("/api/reports/customers/concentration")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hhi.value").value(5555.56))
                .andExpect(jsonPath("$.data.unlinkedRevenue.value").value(200.00))
                .andExpect(jsonPath("$.data.rows[0].customerName").value("Acme"));
    }

    @Test
    @DisplayName("GET /api/reports/receivables/aging keeps noDueDate separate and reports mismatches")
    void testReceivablesAgingShape() throws Exception {
        var report = new ReceivablesAgingReport(
                "USD",
                LocalDate.of(2026, 11, 15),
                new ReportPeriodDto("2026-11-01", "2026-11-30"),
                MetricDto.available(
                        "OUTSTANDING_TOTAL", new BigDecimal("1800.00"), "USD", "INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS"),
                MetricDto.available(
                        "OVERDUE_TOTAL", new BigDecimal("1300.00"), "USD", "OUTSTANDING_WITH_DUE_DATE_BEFORE_AS_OF"),
                MetricDto.partial(
                        "DSO_DAYS",
                        new BigDecimal("23.48"),
                        "DAYS",
                        new BigDecimal("1800.00"),
                        new BigDecimal("2300.00"),
                        "OUTSTANDING_AT_AS_OF_OVER_WINDOW_REVENUE",
                        "PERIOD_END_DSO_APPROXIMATION"),
                List.of(
                        new ReceivablesAgingReport.AgingBucket(
                                "current",
                                MetricDto.available(
                                        "AGING_BUCKET_AMOUNT",
                                        new BigDecimal("300.00"),
                                        "USD",
                                        "OUTSTANDING_IN_BUCKET"),
                                MetricDto.available(
                                        "AGING_BUCKET_SHARE",
                                        new BigDecimal("16.67"),
                                        "PERCENT",
                                        new BigDecimal("300.00"),
                                        new BigDecimal("1800.00"),
                                        "TOTAL_OUTSTANDING"),
                                1),
                        new ReceivablesAgingReport.AgingBucket(
                                "noDueDate",
                                MetricDto.available(
                                        "AGING_BUCKET_AMOUNT",
                                        new BigDecimal("200.00"),
                                        "USD",
                                        "OUTSTANDING_IN_BUCKET"),
                                MetricDto.available(
                                        "AGING_BUCKET_SHARE",
                                        new BigDecimal("11.11"),
                                        "PERCENT",
                                        new BigDecimal("200.00"),
                                        new BigDecimal("1800.00"),
                                        "TOTAL_OUTSTANDING"),
                                1)),
                4,
                1,
                1,
                0,
                0,
                new ReportCompleteness(
                        Map.of("openInvoices", 4),
                        List.of(),
                        List.of("NO_DUE_DATE_IS_A_SEPARATE_BUCKET_AND_NOT_CURRENT")));
        when(receivablesAgingService.calculate(any(), any(), any(), any(), any()))
                .thenReturn(report);

        mockMvc.perform(get("/api/reports/receivables/aging")
                        .param("asOf", "2026-11-15")
                        .param("from", "2026-11-01")
                        .param("to", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outstandingTotal.value").value(1800.00))
                .andExpect(jsonPath("$.data.buckets[1].id").value("noDueDate"))
                .andExpect(jsonPath("$.data.invoicesWithStatusPaymentMismatch").value(1))
                .andExpect(jsonPath("$.data.invoicesWithoutDueDate").value(1));
    }

    @Test
    @DisplayName("GET /api/reports/customers/concentration rejects a limit outside 1..100")
    void testCustomerConcentrationRejectsInvalidLimit() throws Exception {
        mockMvc.perform(get("/api/reports/customers/concentration")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .param("limit", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_LIMIT"));
    }
}
