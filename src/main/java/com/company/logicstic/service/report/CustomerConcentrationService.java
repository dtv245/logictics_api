package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.common.enums.InvoiceStatus;
import com.company.logicstic.dto.report.CustomerConcentrationReport;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.dto.report.ReportPeriodDto;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Concentration is computed over every attributed customer in the period, then
 * the returned rows are trimmed to {@code limit}. Revenue on invoices with no
 * customer link is reported separately and excluded from the denominator,
 * because it cannot be assigned to a customer.
 */
@Service
public class CustomerConcentrationService {

    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final FinancialRoundingPolicy rounding;

    @Autowired
    public CustomerConcentrationService(
            InvoiceRepository invoiceRepository,
            CustomerRepository customerRepository,
            FinancialRoundingPolicy rounding) {
        this.invoiceRepository = invoiceRepository;
        this.customerRepository = customerRepository;
        this.rounding = rounding;
    }

    @Transactional(readOnly = true)
    public CustomerConcentrationReport calculate(
            LocalDate from, LocalDate to, String reportCurrency, int limit, ZoneId zoneId) {
        if (limit < 1 || limit > 100) {
            throw new BadRequestException("INVALID_REPORT_LIMIT", "limit must be between 1 and 100");
        }
        String currency = CurrencyGuard.normalize(reportCurrency != null ? reportCurrency : "USD");
        ZoneId zone = zoneId != null ? zoneId : ZoneOffset.UTC;
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime endExclusive = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        List<Invoice> invoices = invoiceRepository.findByPeriodWithCustomer(start, endExclusive);
        Map<UUID, CustomerTotals> byCustomer = new LinkedHashMap<>();
        BigDecimal attributedRevenue = BigDecimal.ZERO;
        BigDecimal unlinkedRevenue = BigDecimal.ZERO;
        int invoicesWithoutCustomer = 0;
        int revenueInvoices = 0;

        for (Invoice invoice : invoices) {
            if (!InvoiceStatus.fromString(invoice.getStatus()).countsAsRevenue()
                    || invoice.getSubtotalAmount() == null) {
                continue;
            }
            CurrencyGuard.requireSameCurrency(currency, invoice.getSubtotalCurrency());
            BigDecimal revenue = invoice.getSubtotalAmount().multiply(BigDecimal.valueOf(invoice.economicSign()));
            revenueInvoices++;
            Customer customer = invoice.getCustomer();
            if (customer == null) {
                unlinkedRevenue = unlinkedRevenue.add(revenue);
                invoicesWithoutCustomer++;
            } else {
                attributedRevenue = attributedRevenue.add(revenue);
                byCustomer
                        .computeIfAbsent(
                                customer.getId(), id -> new CustomerTotals(customer.getId(), customer.getName()))
                        .add(revenue);
            }
        }

        List<CustomerConcentrationReport.CustomerConcentrationRow> rows = new ArrayList<>();
        for (CustomerTotals totals : byCustomer.values()) {
            BigDecimal revenue = rounding.money(totals.revenue, currency, REPORT);
            MetricDto share = attributedRevenue.signum() > 0
                    ? MetricDto.available(
                            "CUSTOMER_REVENUE_SHARE",
                            rounding.divide(
                                    totals.revenue.multiply(BigDecimal.valueOf(100L)), attributedRevenue, 2, REPORT),
                            "PERCENT",
                            totals.revenue,
                            attributedRevenue,
                            "ATTRIBUTED_REVENUE")
                    : MetricDto.unavailable("CUSTOMER_REVENUE_SHARE", "PERCENT", "NON_POSITIVE_ATTRIBUTED_REVENUE");
            rows.add(new CustomerConcentrationReport.CustomerConcentrationRow(
                    totals.customerId,
                    totals.customerName,
                    MetricDto.available(
                            "CUSTOMER_REVENUE",
                            revenue,
                            currency,
                            "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_BY_INVOICE_CREATED_AT"),
                    share,
                    totals.invoiceCount));
        }
        rows.sort(Comparator.comparing((CustomerConcentrationReport.CustomerConcentrationRow row) ->
                        row.revenue().value())
                .reversed()
                .thenComparing(CustomerConcentrationReport.CustomerConcentrationRow::customerName));

        int considered = rows.size();
        List<CustomerConcentrationReport.CustomerConcentrationRow> limited =
                rows.stream().limit(limit).toList();
        long totalCustomers = customerRepository.count();

        BigDecimal attributedRounded = rounding.money(attributedRevenue, currency, REPORT);
        BigDecimal unlinkedRounded = rounding.money(unlinkedRevenue, currency, REPORT);

        MetricDto attributedMetric = attributedRevenue.signum() > 0
                ? MetricDto.available(
                        "ATTRIBUTED_REVENUE",
                        attributedRounded,
                        currency,
                        "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_WITH_CUSTOMER_LINK")
                : MetricDto.unavailable("ATTRIBUTED_REVENUE", currency, "NON_POSITIVE_ATTRIBUTED_REVENUE");
        MetricDto totalMetric = MetricDto.available(
                "TOTAL_REVENUE",
                rounding.money(attributedRevenue.add(unlinkedRevenue), currency, REPORT),
                currency,
                "ATTRIBUTED_PLUS_UNLINKED_INVOICE_REVENUE");
        MetricDto unlinkedMetric =
                MetricDto.available("UNLINKED_REVENUE", unlinkedRounded, currency, "INVOICES_WITHOUT_CUSTOMER");

        MetricDto top1 = topShare(rows, 1, attributedRevenue, currency);
        MetricDto top3 = topShare(rows, 3, attributedRevenue, currency);
        MetricDto top5 = topShare(rows, 5, attributedRevenue, currency);
        MetricDto hhi = hhi(rows, attributedRevenue, currency);

        Map<String, Integer> sourceRows = new LinkedHashMap<>();
        sourceRows.put("invoicesReadInPeriod", invoices.size());
        sourceRows.put("revenueBearingInvoices", revenueInvoices);
        sourceRows.put("customersWithRevenue", considered);
        sourceRows.put("invoicesWithoutCustomer", invoicesWithoutCustomer);

        List<String> unavailable = new ArrayList<>();
        if (attributedRevenue.signum() <= 0) {
            unavailable.addAll(List.of(
                    "ATTRIBUTED_REVENUE",
                    "CUSTOMER_REVENUE_SHARE",
                    "TOP_1_SHARE",
                    "TOP_3_SHARE",
                    "TOP_5_SHARE",
                    "HHI"));
        }
        unavailable.addAll(List.of("GROSS_MARGIN_PERCENT", "CUSTOMER_DSO_DAYS", "CUSTOMER_REVENUE_PER_MILE"));

        return new CustomerConcentrationReport(
                currency,
                new ReportPeriodDto(from.toString(), to.toString()),
                totalMetric,
                attributedMetric,
                unlinkedMetric,
                top1,
                top3,
                top5,
                hhi,
                considered,
                limited.size(),
                (int) Math.max(0, totalCustomers - considered),
                invoicesWithoutCustomer,
                limit,
                limited,
                new ReportCompleteness(
                        sourceRows,
                        unavailable,
                        List.of(
                                "SHARES_AND_HHI_USE_ATTRIBUTED_REVENUE_ONLY",
                                "TOP_N_AND_HHI_ARE_COMPUTED_BEFORE_LIMIT_IS_APPLIED",
                                "REVENUE_IS_RECOGNIZED_BY_INVOICE_CREATED_AT",
                                "CREDIT_NOTES_ARE_NETTED_THROUGH_ECONOMIC_SIGN",
                                "GROSS_MARGIN_IS_NOT_REPORTED_BECAUSE_COST_HAS_NO_CUSTOMER_ALLOCATION",
                                "REVENUE_PER_MILE_AND_CUSTOMER_DSO_HAVE_NO_CUSTOMER_MILEAGE_ALLOCATION")));
    }

    private MetricDto topShare(
            List<CustomerConcentrationReport.CustomerConcentrationRow> rows,
            int topN,
            BigDecimal attributedRevenue,
            String currency) {
        String code = "TOP_" + topN + "_SHARE";
        if (attributedRevenue.signum() <= 0) {
            return MetricDto.unavailable(code, "PERCENT", "NON_POSITIVE_ATTRIBUTED_REVENUE");
        }
        BigDecimal sum =
                rows.stream().limit(topN).map(row -> row.revenue().value()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return MetricDto.available(
                code,
                rounding.divide(sum.multiply(BigDecimal.valueOf(100L)), attributedRevenue, 2, REPORT),
                "PERCENT",
                sum,
                attributedRevenue,
                "ATTRIBUTED_REVENUE_FULL_DATASET");
    }

    private MetricDto hhi(
            List<CustomerConcentrationReport.CustomerConcentrationRow> rows,
            BigDecimal attributedRevenue,
            String currency) {
        if (attributedRevenue.signum() <= 0) {
            return MetricDto.unavailable("HHI", "INDEX_0_TO_10000", "NON_POSITIVE_ATTRIBUTED_REVENUE");
        }
        BigDecimal sumSquares = BigDecimal.ZERO;
        for (var row : rows) {
            BigDecimal share = row.revenue().value().divide(attributedRevenue, 12, rounding.mode(REPORT));
            sumSquares = sumSquares.add(share.multiply(share));
        }
        return MetricDto.available(
                "HHI",
                sumSquares.multiply(BigDecimal.valueOf(10000L)).setScale(2, rounding.mode(REPORT)),
                "INDEX_0_TO_10000",
                null,
                null,
                "ATTRIBUTED_REVENUE_FULL_DATASET");
    }

    private static final class CustomerTotals {
        private final UUID customerId;
        private final String customerName;
        private BigDecimal revenue = BigDecimal.ZERO;
        private int invoiceCount;

        private CustomerTotals(UUID customerId, String customerName) {
            this.customerId = customerId;
            this.customerName = customerName;
        }

        private void add(BigDecimal amount) {
            revenue = revenue.add(amount);
            invoiceCount++;
        }
    }
}
