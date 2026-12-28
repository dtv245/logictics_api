package com.company.logicstic.controller.report;

import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.common.ReportPeriodValidation;
import com.company.logicstic.domain.fleet.FleetHistory.Report;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.profitability.LaneProfitabilityReport;
import com.company.logicstic.dto.profitability.LoadFinancialSummary;
import com.company.logicstic.dto.profitability.TruckProfitabilityReport;
import com.company.logicstic.dto.report.CostBreakdownReport;
import com.company.logicstic.dto.report.CustomerBalanceReport;
import com.company.logicstic.dto.report.CustomerConcentrationReport;
import com.company.logicstic.dto.report.DeliveryDelayReport;
import com.company.logicstic.dto.report.DriverRankingReport;
import com.company.logicstic.dto.report.ExceptionSummaryReport;
import com.company.logicstic.dto.report.ExecutiveSummaryReport;
import com.company.logicstic.dto.report.ExpenseSummaryReport;
import com.company.logicstic.dto.report.FuelReport;
import com.company.logicstic.dto.report.KnownOperatingCpmReport;
import com.company.logicstic.dto.report.LoadProfitabilityReport;
import com.company.logicstic.dto.report.LoadRevenueSummary;
import com.company.logicstic.dto.report.MaintenanceSummaryReport;
import com.company.logicstic.dto.report.MonthlyFinancialSummary;
import com.company.logicstic.dto.report.OtdReport;
import com.company.logicstic.dto.report.ReceivablesAgingReport;
import com.company.logicstic.dto.report.TransitTimeReport;
import com.company.logicstic.exception.BadRequestException;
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
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReportController {

    private final RevenueCalculator revenueCalculator;
    private final TransitTimeCalculator transitTimeCalculator;
    private final OperationsMetricsService operationsMetricsService;
    private final OperatingCostCalculator operatingCostCalculator;
    private final ProfitabilityService profitabilityService;
    private final FleetHistoryService fleetHistory;
    private final DriverRankingService driverRankingService;
    private final ExecutiveSummaryService executiveSummaryService;
    private final CostBreakdownService costBreakdownService;
    private final CustomerConcentrationService customerConcentrationService;
    private final ReceivablesAgingService receivablesAgingService;
    private final MonthlyMileageService monthlyMileageService;
    private final ZoneId appZoneId;

    @GetMapping({"/reports/fleet/utilization-history", "/reports/fleet/health"})
    public ResponseEntity<ApiResponse<Report>> getFleetHistory(
            @RequestParam UUID policyId,
            @RequestParam List<UUID> truckIds,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate firstDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate exclusiveLastDate,
            @RequestParam(required = false) String businessZoneId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                fleetHistory.report(
                        policyId,
                        truckIds,
                        from,
                        to,
                        firstDate,
                        exclusiveLastDate,
                        businessZoneId,
                        request.getHeader("X-Correlation-Id")),
                request));
    }

    // --- TASK 1.1: REVENUE & BALANCE ---

    @GetMapping("/reports/revenue")
    public ResponseEntity<ApiResponse<LoadRevenueSummary>> getLoadRevenue(
            @RequestParam UUID loadId, @RequestParam(required = false) String currency, HttpServletRequest request) {
        LoadRevenueSummary summary = revenueCalculator.calculateLoadRevenue(loadId, currency);
        return ResponseEntity.ok(ApiResponse.success(summary, request));
    }

    @GetMapping("/customers/{customerId}/balance")
    public ResponseEntity<ApiResponse<CustomerBalanceReport>> getCustomerBalance(
            @PathVariable UUID customerId,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        CustomerBalanceReport report = revenueCalculator.calculateCustomerBalance(customerId, currency);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/financials/monthly")
    public ResponseEntity<ApiResponse<MonthlyFinancialSummary>> getMonthlyFinancials(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.monthly(year, month);
        String reportCurrency = currency != null ? currency : "USD";
        OffsetDateTime from = OffsetDateTime.of(year, month, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime to = from.plusMonths(1);

        var rev = revenueCalculator.calculateRevenueForPeriod(from, to, reportCurrency);
        var exp = operatingCostCalculator.calculateApprovedExpenses(from, to, reportCurrency);
        var maint = operatingCostCalculator.calculateMaintenance(from, to, null, reportCurrency);
        // Maintenance currency is absent in the legacy schema; do not add unlike/unverified money values.
        var knownCost = (MetricAvailability.AVAILABLE.equals(maint.currencyAvailability()))
                ? exp.totalApprovedAmount().add(maint.totalCost())
                : null;
        var mileage = monthlyMileageService.calculate(from, to);

        MonthlyFinancialSummary summary = new MonthlyFinancialSummary(
                year,
                month,
                rev,
                exp.totalApprovedAmount(),
                maint.totalCost(),
                knownCost,
                reportCurrency,
                MetricAvailability.PARTIAL,
                knownCost == null
                        ? "DUPLICATE_SOURCE_NOT_FULLY_RECONCILED;MAINTENANCE_CURRENCY_NOT_STORED"
                        : "DUPLICATE_SOURCE_NOT_FULLY_RECONCILED",
                maint.currency(),
                maint.currencyAvailability(),
                maint.currencyAvailabilityReason(),
                mileage);
        return ResponseEntity.ok(ApiResponse.success(summary, request));
    }

    // --- EXECUTIVE REPORTING ---

    @GetMapping("/reports/executive-summary")
    public ResponseEntity<ApiResponse<ExecutiveSummaryReport>> getExecutiveSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        ExecutiveSummaryReport report = executiveSummaryService.calculate(from, to, appZoneId);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/costs/by-category")
    public ResponseEntity<ApiResponse<CostBreakdownReport>> getCostBreakdown(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        CostBreakdownReport report = costBreakdownService.calculate(from, to, currency, appZoneId);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/customers/concentration")
    public ResponseEntity<ApiResponse<CustomerConcentrationReport>> getCustomerConcentration(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "10") int limit,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        if (limit < 1 || limit > 100) {
            throw new BadRequestException("INVALID_REPORT_LIMIT", "limit must be between 1 and 100");
        }
        CustomerConcentrationReport report =
                customerConcentrationService.calculate(from, to, currency, limit, appZoneId);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/receivables/aging")
    public ResponseEntity<ApiResponse<ReceivablesAgingReport>> getReceivablesAging(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        ReceivablesAgingReport report = receivablesAgingService.calculate(asOf, from, to, currency, appZoneId);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    // --- TASK 1.2: OPERATIONS & OTD ---

    @GetMapping("/reports/operations/on-time-delivery")
    public ResponseEntity<ApiResponse<OtdReport>> getOtdReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        OtdReport report = operationsMetricsService.calculateOtd(from, to);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/operations/delays")
    public ResponseEntity<ApiResponse<DeliveryDelayReport>> getDelayReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        DeliveryDelayReport report = operationsMetricsService.calculateDelays(from, to);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/operations/transit-time")
    public ResponseEntity<ApiResponse<TransitTimeReport>> getTransitTimeReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        return ResponseEntity.ok(ApiResponse.success(transitTimeCalculator.calculate(from, to), request));
    }

    @GetMapping("/reports/operations/exceptions-summary")
    public ResponseEntity<ApiResponse<ExceptionSummaryReport>> getExceptionsSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        ExceptionSummaryReport report = operationsMetricsService.calculateExceptions(from, to);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    // --- TASK 1.3: COSTS & CPM ---

    @GetMapping("/reports/expenses")
    public ResponseEntity<ApiResponse<ExpenseSummaryReport>> getExpensesReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        ExpenseSummaryReport report = operatingCostCalculator.calculateApprovedExpenses(from, to, currency);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/fleet/fuel")
    public ResponseEntity<ApiResponse<FuelReport>> getFuelReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        FuelReport report = operatingCostCalculator.calculateFuelMetrics(from, to, currency);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/fleet/maintenance")
    public ResponseEntity<ApiResponse<MaintenanceSummaryReport>> getMaintenanceReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID truckId,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        MaintenanceSummaryReport report = operatingCostCalculator.calculateMaintenance(from, to, truckId, currency);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/reports/costs/known-operating-cpm")
    public ResponseEntity<ApiResponse<KnownOperatingCpmReport>> getKnownOperatingCpm(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        KnownOperatingCpmReport report = operatingCostCalculator.calculateKnownOperatingCpm(from, to, currency);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }

    @GetMapping("/loads/{loadId}/financial-summary")
    public ResponseEntity<ApiResponse<LoadProfitabilityReport>> getLoadProfitability(
            @PathVariable UUID loadId, @RequestParam(required = false) String currency, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(profitabilityService.byLoad(loadId, currency), request));
    }

    @GetMapping("/reports/profitability/by-load")
    public ResponseEntity<ApiResponse<List<LoadFinancialSummary>>> profitabilityByLoad(
            @RequestParam(required = false) UUID loadId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            HttpServletRequest request) {
        if (loadId != null) {
            return ResponseEntity.ok(
                    ApiResponse.success(List.of(profitabilityService.getLoadFinancialSummary(loadId)), request));
        }
        var summaries = profitabilityService.getAllLoadFinancialSummaries(page, pageSize);
        return ResponseEntity.ok(ApiResponse.successPage(summaries, request));
    }

    @GetMapping("/reports/profitability/by-lane")
    public ResponseEntity<ApiResponse<List<LaneProfitabilityReport>>> profitabilityByLane(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        return ResponseEntity.ok(
                ApiResponse.success(profitabilityService.getLaneProfitabilityReports(from, to), request));
    }

    @GetMapping("/reports/profitability/by-truck")
    public ResponseEntity<ApiResponse<List<TruckProfitabilityReport>>> profitabilityByTruck(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        return ResponseEntity.ok(
                ApiResponse.success(profitabilityService.getTruckProfitabilityReports(from, to), request));
    }

    @GetMapping("/reports/drivers/ranking")
    public ResponseEntity<ApiResponse<DriverRankingReport>> getDriverRanking(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false, defaultValue = "score") String sortBy,
            @RequestParam(required = false, defaultValue = "10") Integer limit,
            HttpServletRequest request) {
        ReportPeriodValidation.validateDateRange(from, to);
        int clampedLimit = limit != null ? Math.min(50, Math.max(1, limit)) : 10;
        DriverRankingReport report = driverRankingService.getRanking(from, to, currency, sortBy, clampedLimit);
        return ResponseEntity.ok(ApiResponse.success(report, request));
    }
}
