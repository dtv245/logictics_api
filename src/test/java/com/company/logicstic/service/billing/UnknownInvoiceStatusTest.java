package com.company.logicstic.service.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.mapper.InvoiceMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceLineRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.PaymentRepository;
import com.company.logicstic.service.calculation.CustomerBalanceCalculator;
import com.company.logicstic.service.calculation.InvoiceReconciliationService;
import com.company.logicstic.service.calculation.RevenueCalculator;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import com.company.logicstic.service.payroll.PercentagePayCalculator;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** An invoice stored with a status the application does not know must stop the work, not pass as a draft. */
class UnknownInvoiceStatusTest {

    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final Invoice invoice = new Invoice();

    @BeforeEach
    void storeAnInvoiceWithAnUnknownStatus() {
        invoice.setId(UUID.randomUUID());
        invoice.setStatus("VOID");
        invoice.setSubtotalAmount(new BigDecimal("100"));
        invoice.setSubtotalCurrency("USD");
    }

    @Test
    void itCannotBeDeletedAsIfItWereADraft() {
        InvoiceService service = new InvoiceService(
                invoices,
                customers,
                mock(LoadRepository.class),
                mock(InvoiceMapper.class),
                mock(InvoiceLineRepository.class));
        when(invoices.findByIdForUpdate(invoice.getId())).thenReturn(Optional.of(invoice));

        assertUnknownStatus(() -> service.delete(invoice.getId()));
        verify(invoices, never()).deleteById(any());
    }

    @Test
    void revenueOfAPeriodIsNotReportedWithoutIt() {
        RevenueCalculator revenue = new RevenueCalculator(
                invoices,
                payments,
                mock(LoadRepository.class),
                mock(InvoiceReconciliationService.class),
                balance(),
                TestRoundingPolicies.standard());
        when(invoices.findByPeriod(null, null)).thenReturn(List.of(invoice));

        assertUnknownStatus(() -> revenue.calculateRevenueForPeriod(null, null, "USD"));
    }

    @Test
    void aCustomerBalanceIsNotReportedWithoutIt() {
        UUID customer = UUID.randomUUID();
        when(customers.existsById(customer)).thenReturn(true);
        when(invoices.findByCustomerId(customer)).thenReturn(List.of(invoice));

        assertUnknownStatus(() -> balance().calculate(customer, "USD"));
    }

    @Test
    void percentagePayIsNotCalculatedFromIt() {
        PercentagePayCalculator pay =
                new PercentagePayCalculator(TestRoundingPolicies.standard(), mock(InvoiceReconciliationService.class));
        DriverPayPolicy policy = new DriverPayPolicy();
        policy.setPayMethod("PERCENT_REVENUE");
        policy.setRevenueBasis("INVOICE_SUBTOTAL");

        assertUnknownStatus(() -> pay.calculate(invoice, policy));
    }

    private CustomerBalanceCalculator balance() {
        return new CustomerBalanceCalculator(customers, invoices, payments, TestRoundingPolicies.standard());
    }

    private static void assertUnknownStatus(Executable work) {
        assertEquals(
                "INVOICE_STATUS_UNKNOWN",
                assertThrows(BadRequestException.class, work).getCode());
    }
}
