package com.company.logicstic.service.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.invoice.CreateInvoiceRequest;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.mapper.InvoiceMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceLineRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

/** BIZ-02: the server owns invoice totals (total = subtotal + tax, one currency). */
@ExtendWith(MockitoExtension.class)
class InvoiceServiceTotalTest {
    @Mock
    InvoiceRepository invoices;

    @Mock
    CustomerRepository customers;

    @Mock
    LoadRepository loads;

    @Mock
    InvoiceMapper mapper;

    @Mock
    InvoiceLineRepository lines;

    private InvoiceService service;

    @BeforeEach
    void setUp() {
        service = new InvoiceService(invoices, customers, loads, mapper, lines);
    }

    @Test
    void createComputesTotalWhenClientOmitsIt() {
        when(mapper.toEntity(any())).thenReturn(new Invoice());
        when(invoices.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        service.create(request("1000.50", "usd", "80.25", "USD", null, null));

        Invoice saved = savedInvoice();
        assertEquals(new BigDecimal("1080.75"), saved.getTotalAmount());
        assertEquals("USD", saved.getTotalCurrency());
        assertEquals("USD", saved.getSubtotalCurrency());
        assertEquals("USD", saved.getTaxTotalCurrency());
    }

    @Test
    void createAcceptsMatchingClientTotalAndOverwritesWithComputedValue() {
        when(mapper.toEntity(any())).thenReturn(new Invoice());
        when(invoices.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        service.create(request("100", "VND", "10", "VND", "110.00", "VND"));

        assertEquals(0, new BigDecimal("110").compareTo(savedInvoice().getTotalAmount()));
    }

    @Test
    void createRejectsTotalThatDoesNotEqualSubtotalPlusTax() {
        var error = assertThrows(
                BadRequestException.class, () -> service.create(request("100", "USD", "10", "USD", "999", "USD")));
        assertEquals("INVOICE_TOTAL_MISMATCH", error.getCode());
        verifyNoInteractions(invoices, mapper);
    }

    @Test
    void createRejectsMixedCurrencies() {
        assertThrows(
                CurrencyMismatchException.class, () -> service.create(request("100", "USD", "10", "VND", null, null)));
        assertThrows(
                CurrencyMismatchException.class, () -> service.create(request("100", "USD", "10", "USD", null, "VND")));
        verifyNoInteractions(invoices, mapper);
    }

    @Test
    void updateRecomputesTotal() {
        UUID id = UUID.randomUUID();
        Invoice existing = new Invoice();
        existing.setId(id);
        existing.setStatus("DRAFT");
        existing.setTotalAmount(new BigDecimal("1"));
        when(invoices.findByIdForUpdate(id)).thenReturn(Optional.of(existing));
        when(invoices.save(any())).thenAnswer(call -> call.getArgument(0));

        service.update(id, request("200", "USD", "20", "USD", null, null));

        assertEquals(new BigDecimal("220"), savedInvoice().getTotalAmount());
    }

    /** The invoice handed to the repository: create uses saveAndFlush (to read back its number), update uses save. */
    private Invoice savedInvoice() {
        return Mockito.mockingDetails(invoices).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals("save")
                        || call.getMethod().getName().equals("saveAndFlush"))
                .map(call -> (Invoice) call.getArgument(0))
                .reduce((first, last) -> last)
                .orElseThrow(() -> new AssertionError("invoice was not saved"));
    }

    private static CreateInvoiceRequest request(
            String subtotal,
            String subtotalCurrency,
            String tax,
            String taxCurrency,
            String total,
            String totalCurrency) {
        return new CreateInvoiceRequest(
                "CUSTOMER",
                "DRAFT",
                null,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal(subtotal),
                subtotalCurrency,
                new BigDecimal(tax),
                taxCurrency,
                total == null ? null : new BigDecimal(total),
                totalCurrency,
                null,
                null,
                null);
    }
}
