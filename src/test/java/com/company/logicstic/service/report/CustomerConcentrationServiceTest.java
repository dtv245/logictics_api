package com.company.logicstic.service.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.dto.report.CustomerConcentrationReport;
import com.company.logicstic.dto.report.CustomerConcentrationReport.CustomerConcentrationRow;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomerConcentrationServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Spy
    private FinancialRoundingPolicy rounding = TestRoundingPolicies.standard();

    @InjectMocks
    private CustomerConcentrationService service;

    @Test
    void sharesAreComputedOverEveryCustomerBeforeTheLimit() {
        Customer large = customer("Large"), small = customer("Small");
        invoices(invoice(small, "100"), invoice(large, "250"), invoice(large, "50"), invoice(null, "600"));
        when(customerRepository.count()).thenReturn(5L);

        CustomerConcentrationReport report = report(1);

        assertThat(report.rows())
                .extracting(CustomerConcentrationRow::customerName)
                .containsExactly("Large");
        assertThat(report.rows().getFirst().shareOfRevenue().value()).isEqualByComparingTo("75");
        assertThat(report.top1Share().value()).isEqualByComparingTo("75");
        assertThat(report.top3Share().value()).isEqualByComparingTo("100");
        assertThat(report.hhi().value()).isEqualByComparingTo("6250");
        assertThat(report.customersConsidered()).isEqualTo(2);
        assertThat(report.customersWithoutRevenue()).isEqualTo(3);
        assertThat(report.attributedRevenue().value()).isEqualByComparingTo("400");
        assertThat(report.unlinkedRevenue().value()).isEqualByComparingTo("600");
        assertThat(report.invoicesWithoutCustomer()).isEqualTo(1);
    }

    @Test
    void creditNotesLowerTheRevenueAndDraftsDoNotCount() {
        Customer customer = customer("Customer");
        Invoice credit = invoice(customer, "100");
        credit.setInvoicePurpose("CREDIT");
        credit.setEconomicSign(-1);
        Invoice draft = invoice(customer, "900");
        draft.setStatus("DRAFT");
        invoices(credit, draft);

        CustomerConcentrationReport report = report(10);

        assertThat(report.totalRevenue().value()).isEqualByComparingTo("-100");
        assertThat(report.hhi().availability()).isEqualTo(MetricAvailability.UNAVAILABLE);
        assertThat(report.completeness().unavailableMetrics()).contains("ATTRIBUTED_REVENUE", "HHI");
    }

    private CustomerConcentrationReport report(int limit) {
        return service.calculate(
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), "USD", limit, ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private void invoices(Invoice... invoices) {
        when(invoiceRepository.findByPeriodWithCustomer(
                        OffsetDateTime.parse("2026-06-01T00:00+07:00"), OffsetDateTime.parse("2026-07-01T00:00+07:00")))
                .thenReturn(List.of(invoices));
    }

    private static Customer customer(String name) {
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setName(name);
        return customer;
    }

    private static Invoice invoice(Customer customer, String subtotal) {
        Invoice invoice = new Invoice();
        invoice.setCustomer(customer);
        invoice.setStatus("ISSUED");
        invoice.setSubtotalAmount(new BigDecimal(subtotal));
        invoice.setSubtotalCurrency("USD");
        return invoice;
    }
}
