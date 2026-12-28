package com.company.logicstic.common.enums;

import com.company.logicstic.exception.BadRequestException;
import java.util.Arrays;
import java.util.Locale;

public enum InvoiceStatus {
    DRAFT,
    ISSUED,
    SENT,
    PARTIALLY_PAID,
    PAID,
    CANCELLED,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED;

    public boolean countsAsRevenue() {
        return this == ISSUED || this == SENT || this == PARTIALLY_PAID || this == PAID;
    }

    /**
     * Reads a stored status. A missing or unknown value is an error: calling it a draft would let an issued
     * invoice be edited or deleted, and would leave its amount out of revenue without a word.
     */
    public static InvoiceStatus fromString(String value) {
        String name = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        for (InvoiceStatus status : values()) {
            if (status.name().equals(name)) {
                return status;
            }
        }
        throw new BadRequestException(
                "INVOICE_STATUS_UNKNOWN",
                "Unknown invoice status '" + value + "'; expected one of " + Arrays.toString(values()));
    }
}
