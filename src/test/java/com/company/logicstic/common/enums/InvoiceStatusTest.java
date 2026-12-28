package com.company.logicstic.common.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class InvoiceStatusTest {

    @ParameterizedTest
    @EnumSource
    void readsEveryStatusWhateverItsCase(InvoiceStatus status) {
        assertEquals(status, InvoiceStatus.fromString(status.name()));
        assertEquals(status, InvoiceStatus.fromString(" " + status.name().toLowerCase() + " "));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "VOID", "PENDING_PAYMENT"})
    void refusesAnythingElseInsteadOfCallingItADraft(String value) {
        BadRequestException error = assertThrows(BadRequestException.class, () -> InvoiceStatus.fromString(value));

        assertEquals("INVOICE_STATUS_UNKNOWN", error.getCode());
    }

    @Test
    void theErrorNamesTheValue() {
        BadRequestException error = assertThrows(BadRequestException.class, () -> InvoiceStatus.fromString("VOID"));

        assertTrue(error.getMessage().contains("VOID"));
    }
}
