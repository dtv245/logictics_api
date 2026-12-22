package com.company.logicstic.service.report;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricDto;
import com.company.logicstic.dto.report.CustomerConcentrationReport;
import com.company.logicstic.dto.report.CustomerConcentrationReport.CustomerConcentrationRow;
import com.company.logicstic.dto.report.ReportCompleteness;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Concentration is computed over every attributed customer in the period, then
 * the returned rows are trimmed to {@code limit}. Revenue on invoices with no
 * customer link is reported separately and excluded from the denominator,
 * because it cannot be assigned to a customer.
 */
@Service
@RequiredArgsConstructor
public class CustomerConcentrationService {

    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final FinancialRoundingPolicy rounding;

    @Transactional(readOnly = true)
    public CustomerConcentrationReport calculate(
            LocalDate from, LocalDate to, String reportCurrency, int limit, ZoneId zoneId) {
        if (limit < 1 || limit > 100) {
            throw new BadRequestException("INVALID_REPORT_LIMIT", "limit must be between 1 and 100");
        }
        String currency = CurrencyGuard.normalize(reportCurrency != null ? reportCurrency : "USD");
        ReportPeriod period = new ReportPeriod(from, to, zoneId);

        List<Invoice> invoices = invoiceRepository.findByPeriodWithCustomer(period.start(), period.endExclusive());
        CustomerRevenue revenue = new CustomerRevenue(currency);
        invoices.forEach(revenue::add);

        List<CustomerConcentrationRow> rows = rows(revenue);
        List<CustomerConcentrationRow> returned = rows.stream().limit(limit).toList();
        return new CustomerConcentrationReport(
                currency,
                period.view(),
                MetricDto.available(
                        "TOTAL_REVENUE",
                        rounding.money(revenue.getAttributed().add(revenue.getUnlinked()), currency, REPORT),
                        currency,
                        "ATTRIBUTED_PLUS_UNLINKED_INVOICE_REVENUE"),
                attributedRevenue(revenue),
                MetricDto.available(
                        "UNLINKED_REVENUE",
                        rounding.money(revenue.getUnlinked(), currency, REPORT),
                        currency,
                        "INVOICES_WITHOUT_CUSTOMER"),
                topShare(rows, 1, revenue.getAttributed()),
                topShare(rows, 3, revenue.getAttributed()),
                topShare(rows, 5, revenue.getAttributed()),
                hhi(rows, revenue.getAttributed()),
                rows.size(),
                returned.size(),
                (int) Math.max(0, customerRepository.count() - rows.size()),
                revenue.getInvoicesWithoutCustomer(),
                limit,
                returned,
                completeness(revenue, invoices.size()));
    }

    /** Every customer with revenue in the period, the largest first. */
    private List<CustomerConcentrationRow> rows(CustomerRevenue revenue) {
        BigDecimal attributed = revenue.getAttributed();
        List<CustomerConcentrationRow> rows = new ArrayList<>();
        for (CustomerRevenue.Share customer : revenue.getCustomers().values()) {
            MetricDto share = attributed.signum() > 0
                    ? MetricDto.available(
                            "CUSTOMER_REVENUE_SHARE",
                            percent(customer.getRevenue(), attributed),
                            "PERCENT",
                            customer.getRevenue(),
                            attributed,
                            "ATTRIBUTED_REVENUE")
                    : MetricDto.unavailable("CUSTOMER_REVENUE_SHARE", "PERCENT", "NON_POSITIVE_ATTRIBUTED_REVENUE");
            rows.add(new CustomerConcentrationRow(
                    customer.getCustomerId(),
                    customer.getCustomerName(),
                    MetricDto.available(
                            "CUSTOMER_REVENUE",
                            rounding.money(customer.getRevenue(), revenue.getCurrency(), REPORT),
                            revenue.getCurrency(),
                            "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_BY_INVOICE_CREATED_AT"),
                    share,
                    customer.getInvoices()));
        }
        rows.sort(Comparator.comparing(
                        (CustomerConcentrationRow row) -> row.revenue().value())
                .reversed()
                .thenComparing(CustomerConcentrationRow::customerName));
        return rows;
    }

    private MetricDto attributedRevenue(CustomerRevenue revenue) {
        if (revenue.getAttributed().signum() <= 0) {
            return MetricDto.unavailable(
                    "ATTRIBUTED_REVENUE", revenue.getCurrency(), "NON_POSITIVE_ATTRIBUTED_REVENUE");
        }
        return MetricDto.available(
                "ATTRIBUTED_REVENUE",
                rounding.money(revenue.getAttributed(), revenue.getCurrency(), REPORT),
                revenue.getCurrency(),
                "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_WITH_CUSTOMER_LINK");
    }

    private MetricDto topShare(List<CustomerConcentrationRow> rows, int topN, BigDecimal attributed) {
        String code = "TOP_" + topN + "_SHARE";
        if (attributed.signum() <= 0) {
            return MetricDto.unavailable(code, "PERCENT", "NON_POSITIVE_ATTRIBUTED_REVENUE");
        }
        BigDecimal sum =
                rows.stream().limit(topN).map(row -> row.revenue().value()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return MetricDto.available(
                code, percent(sum, attributed), "PERCENT", sum, attributed, "ATTRIBUTED_REVENUE_FULL_DATASET");
    }

    private MetricDto hhi(List<CustomerConcentrationRow> rows, BigDecimal attributed) {
        if (attributed.signum() <= 0) {
            return MetricDto.unavailable("HHI", "INDEX_0_TO_10000", "NON_POSITIVE_ATTRIBUTED_REVENUE");
        }
        BigDecimal sumSquares = BigDecimal.ZERO;
        for (CustomerConcentrationRow row : rows) {
            BigDecimal share = row.revenue().value().divide(attributed, 12, rounding.mode(REPORT));
            sumSquares = sumSquares.add(share.multiply(share));
        }
        return MetricDto.available(
                "HHI",
                sumSquares.multiply(BigDecimal.valueOf(10000L)).setScale(2, rounding.mode(REPORT)),
                "INDEX_0_TO_10000",
                "ATTRIBUTED_REVENUE_FULL_DATASET");
    }

    private BigDecimal percent(BigDecimal part, BigDecimal whole) {
        return rounding.divide(part.multiply(BigDecimal.valueOf(100L)), whole, 2, REPORT);
    }

    private static ReportCompleteness completeness(CustomerRevenue revenue, int invoicesRead) {
        Map<String, Integer> sourceRows = new LinkedHashMap<>();
        sourceRows.put("invoicesReadInPeriod", invoicesRead);
        sourceRows.put("revenueBearingInvoices", revenue.getRevenueInvoices());
        sourceRows.put("customersWithRevenue", revenue.getCustomers().size());
        sourceRows.put("invoicesWithoutCustomer", revenue.getInvoicesWithoutCustomer());

        List<String> unavailable = new ArrayList<>();
        if (revenue.getAttributed().signum() <= 0) {
            unavailable.addAll(List.of(
                    "ATTRIBUTED_REVENUE",
                    "CUSTOMER_REVENUE_SHARE",
                    "TOP_1_SHARE",
                    "TOP_3_SHARE",
                    "TOP_5_SHARE",
                    "HHI"));
        }
        unavailable.addAll(List.of("GROSS_MARGIN_PERCENT", "CUSTOMER_DSO_DAYS", "CUSTOMER_REVENUE_PER_MILE"));

        return new ReportCompleteness(
                sourceRows,
                unavailable,
                List.of(
                        "SHARES_AND_HHI_USE_ATTRIBUTED_REVENUE_ONLY",
                        "TOP_N_AND_HHI_ARE_COMPUTED_BEFORE_LIMIT_IS_APPLIED",
                        "REVENUE_IS_RECOGNIZED_BY_INVOICE_CREATED_AT",
                        "CREDIT_NOTES_ARE_NETTED_THROUGH_ECONOMIC_SIGN",
                        "GROSS_MARGIN_IS_NOT_REPORTED_BECAUSE_COST_HAS_NO_CUSTOMER_ALLOCATION",
                        "REVENUE_PER_MILE_AND_CUSTOMER_DSO_HAVE_NO_CUSTOMER_MILEAGE_ALLOCATION"));
    }
}
