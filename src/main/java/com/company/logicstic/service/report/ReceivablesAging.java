package com.company.logicstic.service.report;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Payment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;

/** Adds up what is still owed on one day, by how long it has been due. */
@Getter
final class ReceivablesAging {

    private static final Set<String> SETTLED = Set.of("COMPLETED", "PAID", "SUCCEEDED", "SETTLED");
    private static final Set<String> NOT_SETTLED = Set.of("PENDING", "CANCELLED", "VOID");
    private static final Set<String> DEBIT_PURPOSES = Set.of("PRIMARY", "SUPPLEMENTAL", "REBILL");

    private final String currency;
    private final LocalDate asOf;
    private final OffsetDateTime asOfStart;
    private final Map<String, Bucket> buckets = new LinkedHashMap<>();
    private BigDecimal outstanding = BigDecimal.ZERO;
    private BigDecimal overdue = BigDecimal.ZERO;
    private int openInvoices;
    private int invoicesWithoutDueDate;
    private int statusPaymentMismatches;
    private int overpaidInvoices;
    private int settledPayments;
    private int notSettledPayments;
    private int unresolvedPayments;
    private int creditNotesExcluded;
    private int invalidEconomicSignsExcluded;

    ReceivablesAging(String currency, LocalDate asOf, ZoneId zone) {
        this.currency = currency;
        this.asOf = asOf;
        this.asOfStart = asOf.atStartOfDay(zone == null ? ZoneOffset.UTC : zone).toOffsetDateTime();
        for (String bucket : List.of("current", "days1To30", "days31To60", "days61To90", "over90", "noDueDate")) {
            buckets.put(bucket, new Bucket());
        }
    }

    void add(Invoice invoice, List<Payment> payments) {
        if (invoice.getTotalAmount() == null || !isReceivable(invoice)) {
            return;
        }
        CurrencyGuard.requireSameCurrency(currency, invoice.getTotalCurrency());
        BigDecimal open = invoice.getTotalAmount().subtract(settledAmount(payments));
        if (open.signum() < 0) {
            overpaidInvoices++;
            open = BigDecimal.ZERO;
        }
        if (statusDisagreesWithPayments(invoice, open)) {
            statusPaymentMismatches++;
        }
        if (open.signum() > 0) {
            addOpen(invoice.getDueDate(), open);
        }
    }

    /**
     * A credit note is not a receivable: its positive row total is negated through
     * economic sign in revenue/balance reports. Adding it here would increase money
     * owed, so it is excluded and counted.
     */
    private boolean isReceivable(Invoice invoice) {
        String purpose = invoice.getInvoicePurpose();
        if ("CREDIT".equals(normalize(purpose))) {
            creditNotesExcluded++;
            return false;
        }
        Integer sign = invoice.getEconomicSign();
        boolean isDebit = purpose == null
                ? sign == null || sign == 1
                : DEBIT_PURPOSES.contains(purpose) && sign != null && sign == 1;
        if (!isDebit) {
            invalidEconomicSignsExcluded++;
        }
        return isDebit;
    }

    private BigDecimal settledAmount(List<Payment> payments) {
        BigDecimal paid = BigDecimal.ZERO;
        for (Payment payment : payments) {
            String status = normalize(payment.getStatus());
            if (NOT_SETTLED.contains(status)) {
                notSettledPayments++;
            } else if (!SETTLED.contains(status) || payment.getAmountAmount() == null) {
                unresolvedPayments++;
            } else {
                CurrencyGuard.requireSameCurrency(currency, payment.getAmountCurrency());
                paid = paid.add(payment.getAmountAmount());
                settledPayments++;
            }
        }
        return paid;
    }

    private static boolean statusDisagreesWithPayments(Invoice invoice, BigDecimal open) {
        return switch (normalize(invoice.getStatus())) {
            case "PAID" -> open.signum() > 0;
            case "PARTIALLY_PAID" -> open.signum() == 0 || open.compareTo(invoice.getTotalAmount()) >= 0;
            case "ISSUED", "SENT" -> open.signum() == 0;
            default -> false;
        };
    }

    private void addOpen(OffsetDateTime dueDate, BigDecimal open) {
        openInvoices++;
        outstanding = outstanding.add(open);
        String bucket = "current";
        if (dueDate == null) {
            bucket = "noDueDate";
            invoicesWithoutDueDate++;
        } else if (dueDate.isBefore(asOfStart)) {
            long days = ChronoUnit.DAYS.between(dueDate.toLocalDate(), asOf);
            bucket = days <= 30 ? "days1To30" : days <= 60 ? "days31To60" : days <= 90 ? "days61To90" : "over90";
            overdue = overdue.add(open);
        }
        buckets.get(bucket).add(open);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    @Getter
    static final class Bucket {
        private BigDecimal amount = BigDecimal.ZERO;
        private int invoices;

        private void add(BigDecimal open) {
            amount = amount.add(open);
            invoices++;
        }
    }
}
