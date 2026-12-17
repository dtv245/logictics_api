package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricDto;
import java.util.List;
import java.util.UUID;

/**
 * Customer revenue concentration for a closed period. Shares, top-N shares and
 * HHI are calculated over every attributed customer before {@code limit} trims
 * the returned rows. Revenue without a customer link is reported separately and
 * is not part of the concentration denominator.
 */
public record CustomerConcentrationReport(
        String currency,
        ReportPeriodDto period,
        MetricDto totalRevenue,
        MetricDto attributedRevenue,
        MetricDto unlinkedRevenue,
        MetricDto top1Share,
        MetricDto top3Share,
        MetricDto top5Share,
        MetricDto hhi,
        int customersConsidered,
        int customersReturned,
        int customersWithoutRevenue,
        int invoicesWithoutCustomer,
        int limit,
        List<CustomerConcentrationRow> rows,
        ReportCompleteness completeness
) {
    public CustomerConcentrationReport {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    public record CustomerConcentrationRow(
            UUID customerId,
            String customerName,
            MetricDto revenue,
            MetricDto shareOfRevenue,
            int invoiceCount
    ) {}
}
