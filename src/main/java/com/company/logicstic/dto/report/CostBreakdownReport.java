package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricDto;
import java.util.List;

/**
 * Approved-expense cost structure by category. Derived shipment-cost
 * projections and allocation estimates are deliberately excluded so the same
 * expense is not counted twice.
 */
public record CostBreakdownReport(
        String currency,
        ReportPeriodDto period,
        ReportPeriodDto previousPeriod,
        MetricDto totalCost,
        MetricDto maintenanceCost,
        int maintenanceRecordCount,
        int ambiguousTruckLinkCount,
        List<CostCategoryItem> categories,
        ReportCompleteness completeness
) {
    public CostBreakdownReport {
        categories = categories == null ? List.of() : List.copyOf(categories);
    }

    public record CostCategoryItem(
            String category,
            MetricDto currentTotal,
            MetricDto previousTotal,
            MetricDto shareOfTotal,
            int currentRowCount,
            int previousRowCount
    ) {}
}
