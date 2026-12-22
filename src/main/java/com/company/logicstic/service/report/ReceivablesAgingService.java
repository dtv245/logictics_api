package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.dto.report.ReceivablesAgingReport;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Payment;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.PaymentRepository;
import com.company.logicstic.service.calculation.RevenueCalculator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Outstanding is invoice total minus settled payments. A status string never
 * decides whether money is still owed. A missing due date is a separate bucket,
 * and a status/payment disagreement is counted on the response.
 */
@Service
public class ReceivablesAgingService {

    private static final Set<String> SETTLED = Set.of("COMPLETED", "PAID", "SUCCEEDED", "SETTLED");
    private static final Set<String> NOT_SETTLED = Set.of("PENDING", "CANCELLED", "VOID");
    private static final List<String> BUCKETS =
            List.of("current", "days1To30", "days31To60", "days61To90", "over90", "noDueDate");

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final RevenueCalculator revenueCalculator;
    private final FinancialRoundingPolicy rounding;

    @Autowired
    public ReceivablesAgingService(
            InvoiceRepository invoiceRepository,
            PaymentRepository paymentRepository,
            RevenueCalculator revenueCalculator,
            FinancialRoundingPolicy rounding) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.revenueCalculator = revenueCalculator;
        this.rounding = rounding;
    }

    @Transactional(readOnly = true)
    public ReceivablesAgingReport calculate(
            LocalDate asOf, LocalDate revenueFrom, LocalDate revenueTo, String reportCurrency, ZoneId zoneId) {
        if ((revenueFrom == null) != (revenueTo == null)) {
            throw new BadRequestException(
                    "INCOMPLETE_REVENUE_WINDOW", "from and to must be provided together for DSO, or both omitted");
        }
        String currency = CurrencyGuard.normalize(reportCurrency != null ? reportCurrency : "USD");
        ZoneId zone = zoneId != null ? zoneId : ZoneOffset.UTC;
        OffsetDateTime asOfStart = asOf.atStartOfDay(zone).toOffsetDateTime();

        List<Invoice> invoices = invoiceRepository.findRevenueBearingWithCustomer();
        Map<UUID, List<Payment>> paymentsByInvoice = paymentRepository.findForRevenueBearingInvoices().stream()
                .filter(payment -> payment.getInvoice() != null)
                .collect(Collectors.groupingBy(payment -> payment.getInvoice().getId()));

        Map<String, BucketTotals> buckets = new LinkedHashMap<>();
        for (String bucket : BUCKETS) {
            buckets.put(bucket, new BucketTotals());
        }

        BigDecimal outstandingTotal = BigDecimal.ZERO;
        BigDecimal overdueTotal = BigDecimal.ZERO;
        int openInvoices = 0;
        int invoicesWithoutDueDate = 0;
        int statusPaymentMismatch = 0;
        int unresolvedPaymentStatus = 0;
        int overpaidInvoices = 0;
        int settledPayments = 0;
        int notSettledPayments = 0;
        int creditNotesExcluded = 0;
        int invalidEconomicSignInvoices = 0;

        for (Invoice invoice : invoices) {
            if (invoice.getTotalAmount() == null) {
                continue;
            }
            // A credit note is not a receivable: its positive row total is
            // negated through economic sign in revenue/balance reports. Adding
            // it here would increase money owed, so it is excluded and counted.
            String purpose = invoice.getInvoicePurpose();
            if ("CREDIT".equals(normalize(purpose))) {
                creditNotesExcluded++;
                continue;
            }
            boolean validDebitSign = purpose == null
                    ? invoice.getEconomicSign() == null || invoice.getEconomicSign() == 1
                    : Set.of("PRIMARY", "SUPPLEMENTAL", "REBILL").contains(purpose)
                            && invoice.getEconomicSign() != null
                            && invoice.getEconomicSign() == 1;
            if (!validDebitSign) {
                invalidEconomicSignInvoices++;
                continue;
            }
            CurrencyGuard.requireSameCurrency(currency, invoice.getTotalCurrency());
            BigDecimal paid = BigDecimal.ZERO;
            for (Payment payment : paymentsByInvoice.getOrDefault(invoice.getId(), List.of())) {
                String paymentStatus = normalize(payment.getStatus());
                if (SETTLED.contains(paymentStatus)) {
                    if (payment.getAmountAmount() == null) {
                        unresolvedPaymentStatus++;
                        continue;
                    }
                    CurrencyGuard.requireSameCurrency(currency, payment.getAmountCurrency());
                    paid = paid.add(payment.getAmountAmount());
                    settledPayments++;
                } else if (NOT_SETTLED.contains(paymentStatus)) {
                    notSettledPayments++;
                } else {
                    unresolvedPaymentStatus++;
                }
            }

            BigDecimal outstanding = invoice.getTotalAmount().subtract(paid);
            if (outstanding.signum() < 0) {
                overpaidInvoices++;
                outstanding = BigDecimal.ZERO;
            }
            String invoiceStatus = normalize(invoice.getStatus());
            if (statusPaymentMismatch(invoiceStatus, outstanding, invoice.getTotalAmount())) {
                statusPaymentMismatch++;
            }
            if (outstanding.signum() == 0) {
                continue;
            }

            openInvoices++;
            outstandingTotal = outstandingTotal.add(outstanding);
            String bucket;
            if (invoice.getDueDate() == null) {
                bucket = "noDueDate";
                invoicesWithoutDueDate++;
            } else if (invoice.getDueDate().isBefore(asOfStart)) {
                long days = ChronoUnit.DAYS.between(invoice.getDueDate().toLocalDate(), asOf);
                bucket = days <= 30 ? "days1To30" : days <= 60 ? "days31To60" : days <= 90 ? "days61To90" : "over90";
                overdueTotal = overdueTotal.add(outstanding);
            } else {
                bucket = "current";
            }
            buckets.get(bucket).add(outstanding);
        }

        List<ReceivablesAgingReport.AgingBucket> bucketDtos = new ArrayList<>();
        for (String bucket : BUCKETS) {
            BucketTotals totals = buckets.get(bucket);
            MetricDto amount = MetricDto.available(
                    "AGING_BUCKET_AMOUNT",
                    rounding.money(totals.amount, currency, REPORT),
                    currency,
                    "OUTSTANDING_IN_BUCKET");
            MetricDto share = outstandingTotal.signum() > 0
                    ? MetricDto.available(
                            "AGING_BUCKET_SHARE",
                            rounding.divide(
                                    totals.amount.multiply(BigDecimal.valueOf(100L)), outstandingTotal, 2, REPORT),
                            "PERCENT",
                            totals.amount,
                            outstandingTotal,
                            "TOTAL_OUTSTANDING")
                    : MetricDto.unavailable("AGING_BUCKET_SHARE", "PERCENT", "ZERO_OUTSTANDING");
            bucketDtos.add(new ReceivablesAgingReport.AgingBucket(bucket, amount, share, totals.count));
        }

        MetricDto outstandingMetric = MetricDto.available(
                "OUTSTANDING_TOTAL",
                rounding.money(outstandingTotal, currency, REPORT),
                currency,
                "INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS");
        MetricDto overdueMetric = MetricDto.available(
                "OVERDUE_TOTAL",
                rounding.money(overdueTotal, currency, REPORT),
                currency,
                "OUTSTANDING_WITH_DUE_DATE_BEFORE_AS_OF");
        MetricDto dso = dso(revenueFrom, revenueTo, outstandingTotal, currency, zone);

        Map<String, Integer> sourceRows = new LinkedHashMap<>();
        sourceRows.put("revenueBearingInvoices", invoices.size());
        sourceRows.put("openInvoices", openInvoices);
        sourceRows.put("settledPayments", settledPayments);
        sourceRows.put("pendingOrVoidPayments", notSettledPayments);
        sourceRows.put("unresolvedPayments", unresolvedPaymentStatus);
        sourceRows.put("creditNotesExcluded", creditNotesExcluded);
        sourceRows.put("invalidEconomicSignInvoicesExcluded", invalidEconomicSignInvoices);

        List<String> unavailable = new ArrayList<>();
        // PARTIAL is a real value with a documented caveat, not an unavailable metric.
        if (dso.availability() == MetricAvailability.UNAVAILABLE) {
            unavailable.add("DSO_DAYS");
        }
        if (outstandingTotal.signum() == 0) {
            unavailable.add("AGING_BUCKET_SHARE");
        }
        List<String> limitations = new ArrayList<>(List.of(
                "OUTSTANDING_IS_INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS",
                "PENDING_CANCELLED_AND_VOID_PAYMENTS_ARE_NOT_SETTLED",
                "NO_DUE_DATE_IS_A_SEPARATE_BUCKET_AND_NOT_CURRENT",
                "STATUS_PAYMENT_MISMATCHES_ARE_COUNTED_NOT_RESOLVED",
                "CREDIT_NOTES_ARE_EXCLUDED_FROM_RECEIVABLES",
                "INVALID_ECONOMIC_SIGN_INVOICES_ARE_EXCLUDED_AND_COUNTED"));
        if (revenueFrom != null) {
            limitations.add("DSO_IS_A_PERIOD_END_APPROXIMATION_USING_WINDOW_REVENUE");
        }

        return new ReceivablesAgingReport(
                currency,
                asOf,
                revenueFrom == null ? null : new ReportPeriodDto(revenueFrom.toString(), revenueTo.toString()),
                outstandingMetric,
                overdueMetric,
                dso,
                bucketDtos,
                openInvoices,
                invoicesWithoutDueDate,
                statusPaymentMismatch,
                unresolvedPaymentStatus,
                overpaidInvoices,
                new ReportCompleteness(sourceRows, unavailable, limitations));
    }

    private MetricDto dso(LocalDate from, LocalDate to, BigDecimal outstanding, String currency, ZoneId zone) {
        if (from == null) {
            return MetricDto.unavailable("DSO_DAYS", "DAYS", "REVENUE_WINDOW_REQUIRED");
        }
        if (outstanding.signum() == 0) {
            return MetricDto.available(
                    "DSO_DAYS", BigDecimal.ZERO.setScale(2, rounding.mode(REPORT)), "DAYS", "ZERO_OUTSTANDING");
        }
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime endExclusive = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        BigDecimal revenue = revenueCalculator.calculateRevenueForPeriod(start, endExclusive, currency);
        if (revenue.signum() <= 0) {
            return MetricDto.unavailable("DSO_DAYS", "DAYS", "ZERO_WINDOW_REVENUE");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        BigDecimal value = rounding.divide(outstanding.multiply(BigDecimal.valueOf(days)), revenue, 2, REPORT);
        return MetricDto.partial(
                "DSO_DAYS",
                value,
                "DAYS",
                outstanding,
                revenue,
                "OUTSTANDING_AT_AS_OF_OVER_WINDOW_REVENUE",
                "PERIOD_END_DSO_APPROXIMATION");
    }

    private boolean statusPaymentMismatch(String status, BigDecimal outstanding, BigDecimal total) {
        return switch (status) {
            case "PAID" -> outstanding.signum() > 0;
            case "PARTIALLY_PAID" -> outstanding.signum() == 0 || outstanding.compareTo(total) >= 0;
            case "ISSUED", "SENT" -> outstanding.signum() == 0;
            default -> false;
        };
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static final class BucketTotals {
        private BigDecimal amount = BigDecimal.ZERO;
        private int count;

        private void add(BigDecimal value) {
            amount = amount.add(value);
            count++;
        }
    }
}
