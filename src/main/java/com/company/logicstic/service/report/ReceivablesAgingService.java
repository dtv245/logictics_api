package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.dto.report.ReceivablesAgingReport;
import com.company.logicstic.dto.report.ReceivablesAgingReport.AgingBucket;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Payment;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.PaymentRepository;
import com.company.logicstic.service.calculation.RevenueCalculator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Outstanding is invoice total minus settled payments. A status string never
 * decides whether money is still owed. A missing due date is a separate bucket,
 * and a status/payment disagreement is counted on the response.
 */
@Service
@RequiredArgsConstructor
public class ReceivablesAgingService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final RevenueCalculator revenueCalculator;
    private final FinancialRoundingPolicy rounding;

    @Transactional(readOnly = true)
    public ReceivablesAgingReport calculate(
            LocalDate asOf, LocalDate revenueFrom, LocalDate revenueTo, String reportCurrency, ZoneId zoneId) {
        if ((revenueFrom == null) != (revenueTo == null)) {
            throw new BadRequestException(
                    "INCOMPLETE_REVENUE_WINDOW", "from and to must be provided together for DSO, or both omitted");
        }
        String currency = CurrencyGuard.normalize(reportCurrency != null ? reportCurrency : "USD");
        ReportPeriod revenueWindow = revenueFrom == null ? null : new ReportPeriod(revenueFrom, revenueTo, zoneId);

        List<Invoice> invoices = invoiceRepository.findRevenueBearingWithCustomer();
        Map<UUID, List<Payment>> paymentsByInvoice = paymentRepository.findForRevenueBearingInvoices().stream()
                .filter(payment -> payment.getInvoice() != null)
                .collect(Collectors.groupingBy(payment -> payment.getInvoice().getId()));
        ReceivablesAging aging = new ReceivablesAging(currency, asOf, zoneId);
        for (Invoice invoice : invoices) {
            aging.add(invoice, paymentsByInvoice.getOrDefault(invoice.getId(), List.of()));
        }

        MetricDto dso = dso(revenueWindow, aging);
        return new ReceivablesAgingReport(
                currency,
                asOf,
                revenueWindow == null ? null : revenueWindow.view(),
                MetricDto.available(
                        "OUTSTANDING_TOTAL",
                        rounding.money(aging.getOutstanding(), currency, REPORT),
                        currency,
                        "INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS"),
                MetricDto.available(
                        "OVERDUE_TOTAL",
                        rounding.money(aging.getOverdue(), currency, REPORT),
                        currency,
                        "OUTSTANDING_WITH_DUE_DATE_BEFORE_AS_OF"),
                dso,
                buckets(aging),
                aging.getOpenInvoices(),
                aging.getInvoicesWithoutDueDate(),
                aging.getStatusPaymentMismatches(),
                aging.getUnresolvedPayments(),
                aging.getOverpaidInvoices(),
                completeness(aging, invoices.size(), dso, revenueWindow != null));
    }

    private MetricDto dso(ReportPeriod revenueWindow, ReceivablesAging aging) {
        if (revenueWindow == null) {
            return MetricDto.unavailable("DSO_DAYS", "DAYS", "REVENUE_WINDOW_REQUIRED");
        }
        BigDecimal outstanding = aging.getOutstanding();
        if (outstanding.signum() == 0) {
            return MetricDto.available(
                    "DSO_DAYS", BigDecimal.ZERO.setScale(2, rounding.mode(REPORT)), "DAYS", "ZERO_OUTSTANDING");
        }
        BigDecimal revenue = revenueCalculator.calculateRevenueForPeriod(
                revenueWindow.start(), revenueWindow.endExclusive(), aging.getCurrency());
        if (revenue.signum() <= 0) {
            return MetricDto.unavailable("DSO_DAYS", "DAYS", "ZERO_WINDOW_REVENUE");
        }
        BigDecimal value =
                rounding.divide(outstanding.multiply(BigDecimal.valueOf(revenueWindow.days())), revenue, 2, REPORT);
        return MetricDto.partial(
                "DSO_DAYS",
                value,
                "DAYS",
                outstanding,
                revenue,
                "OUTSTANDING_AT_AS_OF_OVER_WINDOW_REVENUE",
                "PERIOD_END_DSO_APPROXIMATION");
    }

    private List<AgingBucket> buckets(ReceivablesAging aging) {
        BigDecimal outstanding = aging.getOutstanding();
        List<AgingBucket> buckets = new ArrayList<>();
        aging.getBuckets().forEach((id, bucket) -> {
            MetricDto amount = MetricDto.available(
                    "AGING_BUCKET_AMOUNT",
                    rounding.money(bucket.getAmount(), aging.getCurrency(), REPORT),
                    aging.getCurrency(),
                    "OUTSTANDING_IN_BUCKET");
            MetricDto share = outstanding.signum() > 0
                    ? MetricDto.available(
                            "AGING_BUCKET_SHARE",
                            rounding.divide(
                                    bucket.getAmount().multiply(BigDecimal.valueOf(100L)), outstanding, 2, REPORT),
                            "PERCENT",
                            bucket.getAmount(),
                            outstanding,
                            "TOTAL_OUTSTANDING")
                    : MetricDto.unavailable("AGING_BUCKET_SHARE", "PERCENT", "ZERO_OUTSTANDING");
            buckets.add(new AgingBucket(id, amount, share, bucket.getInvoices()));
        });
        return buckets;
    }

    private static ReportCompleteness completeness(
            ReceivablesAging aging, int invoices, MetricDto dso, boolean hasRevenueWindow) {
        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("revenueBearingInvoices", invoices);
        rows.put("openInvoices", aging.getOpenInvoices());
        rows.put("settledPayments", aging.getSettledPayments());
        rows.put("pendingOrVoidPayments", aging.getNotSettledPayments());
        rows.put("unresolvedPayments", aging.getUnresolvedPayments());
        rows.put("creditNotesExcluded", aging.getCreditNotesExcluded());
        rows.put("invalidEconomicSignInvoicesExcluded", aging.getInvalidEconomicSignsExcluded());

        List<String> unavailable = new ArrayList<>();
        // PARTIAL is a real value with a documented caveat, not an unavailable metric.
        if (dso.availability() == MetricAvailability.UNAVAILABLE) {
            unavailable.add("DSO_DAYS");
        }
        if (aging.getOutstanding().signum() == 0) {
            unavailable.add("AGING_BUCKET_SHARE");
        }

        List<String> limitations = new ArrayList<>(List.of(
                "OUTSTANDING_IS_INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS",
                "PENDING_CANCELLED_AND_VOID_PAYMENTS_ARE_NOT_SETTLED",
                "NO_DUE_DATE_IS_A_SEPARATE_BUCKET_AND_NOT_CURRENT",
                "STATUS_PAYMENT_MISMATCHES_ARE_COUNTED_NOT_RESOLVED",
                "CREDIT_NOTES_ARE_EXCLUDED_FROM_RECEIVABLES",
                "INVALID_ECONOMIC_SIGN_INVOICES_ARE_EXCLUDED_AND_COUNTED"));
        if (hasRevenueWindow) {
            limitations.add("DSO_IS_A_PERIOD_END_APPROXIMATION_USING_WINDOW_REVENUE");
        }
        return new ReportCompleteness(rows, unavailable, limitations);
    }
}
