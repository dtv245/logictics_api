package com.company.logicstic.service.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

import com.company.logicstic.dto.invoice.CreateInvoiceRequest;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.mapper.InvoiceMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceLineRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceLegacyPayrollTest {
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
    void createRejectsLegacyPayrollFieldsBeforePersistence() {
        var error = assertThrows(
                BadRequestException.class, () -> service.create(request(UUID.randomUUID(), null, null, null)));
        assertEquals("INVOICE_LEGACY_PAYROLL_FIELD", error.getCode());
        verifyNoInteractions(invoices, customers, loads, mapper);
    }

    @Test
    void updateRejectsLegacyPayrollFieldsBeforeLoadingInvoice() {
        var error = assertThrows(
                BadRequestException.class,
                () -> service.update(
                        UUID.randomUUID(), request(null, OffsetDateTime.parse("2026-01-01T00:00:00Z"), null, null)));
        assertEquals("INVOICE_LEGACY_PAYROLL_FIELD", error.getCode());
        verifyNoInteractions(invoices, customers, loads, mapper);
    }

    @Test
    void employeeLegacySearchFilterIsRejectedInsteadOfSilentlyIgnored() {
        var error = assertThrows(
                BadRequestException.class,
                () -> service.search(null, null, null, null, null, null, UUID.randomUUID(), 1, 20, "number", true));
        assertEquals("INVOICE_LEGACY_PAYROLL_FIELD", error.getCode());
        verifyNoInteractions(invoices, customers, loads, mapper);
    }

    @Test
    void createRejectsStatusTheBillingGuardCannotInterpret() {
        var request = new CreateInvoiceRequest(
                "CUSTOMER",
                "SOMEDAY",
                null,
                null,
                null,
                null,
                null,
                null,
                BigDecimal.ZERO,
                "USD",
                BigDecimal.ZERO,
                "USD",
                BigDecimal.ZERO,
                "USD",
                null,
                null,
                null);

        var error = assertThrows(BadRequestException.class, () -> service.create(request));

        assertEquals("INVOICE_STATUS_INVALID", error.getCode());
        verifyNoInteractions(invoices, customers, loads, mapper);
    }

    @Test
    void updateRejectsCancelledInvoiceWithConflict() {
        UUID invoiceId = UUID.randomUUID();
        Invoice existing = new Invoice();
        existing.setId(invoiceId);
        existing.setStatus("CANCELLED");

        Mockito.when(invoices.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(existing));

        var request = new CreateInvoiceRequest(
                "CUSTOMER",
                "DRAFT",
                null,
                null,
                null,
                null,
                null,
                null,
                BigDecimal.ZERO,
                "USD",
                BigDecimal.ZERO,
                "USD",
                BigDecimal.ZERO,
                "USD",
                null,
                null,
                null);

        var ex = assertThrows(ApiException.class, () -> service.update(invoiceId, request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("INVOICE_HISTORY_IMMUTABLE", ex.getCode());
        assertEquals("CANCELLED", ex.getParams().get("status"));
    }

    @Test
    void deleteRejectsCancelledInvoiceWithConflict() {
        UUID invoiceId = UUID.randomUUID();
        Invoice existing = new Invoice();
        existing.setId(invoiceId);
        existing.setStatus("CANCELLED");

        Mockito.when(invoices.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(existing));

        var ex = assertThrows(ApiException.class, () -> service.delete(invoiceId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("INVOICE_HISTORY_IMMUTABLE", ex.getCode());
        assertEquals("CANCELLED", ex.getParams().get("status"));
    }

    @Test
    void deleteRejectsRejectedInvoiceWithConflict() {
        UUID invoiceId = UUID.randomUUID();
        Invoice existing = new Invoice();
        existing.setId(invoiceId);
        existing.setStatus("REJECTED");

        Mockito.when(invoices.findByIdForUpdate(invoiceId)).thenReturn(Optional.of(existing));

        var ex = assertThrows(ApiException.class, () -> service.delete(invoiceId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("INVOICE_HISTORY_IMMUTABLE", ex.getCode());
        assertEquals("REJECTED", ex.getParams().get("status"));
    }

    private CreateInvoiceRequest request(
            UUID employeeId, OffsetDateTime periodStart, OffsetDateTime periodEnd, Double distance) {
        return new CreateInvoiceRequest(
                "CUSTOMER",
                "DRAFT",
                null,
                null,
                null,
                null,
                null,
                employeeId,
                BigDecimal.ZERO,
                "USD",
                BigDecimal.ZERO,
                "USD",
                BigDecimal.ZERO,
                "USD",
                periodStart,
                periodEnd,
                distance);
    }
}
