package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricDto;
import java.time.LocalDate;
import java.util.List;

/**
 * Outstanding receivables derived from invoice totals minus settled payments,
 * not from the invoice status string. Invoices without a due date stay in their
 * own bucket and are never folded into "current".
 */
public record ReceivablesAgingReport(
        String currency,
        LocalDate asOf,
        ReportPeriodDto revenueWindow,
        MetricDto outstandingTotal,
        MetricDto overdueTotal,
        MetricDto dsoDays,
        List<AgingBucket> buckets,
        int invoiceCount,
        int invoicesWithoutDueDate,
        int invoicesWithStatusPaymentMismatch,
        int unresolvedPaymentStatusCount,
        int overpaidInvoiceCount,
        ReportCompleteness completeness
) {
    public ReceivablesAgingReport {
        buckets = buckets == null ? List.of() : List.copyOf(buckets);
    }

    public record AgingBucket(
            String id,
            MetricDto amount,
            MetricDto shareOfOutstanding,
            int invoiceCount
    ) {}
}
