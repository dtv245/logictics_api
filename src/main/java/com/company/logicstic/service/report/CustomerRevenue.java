package com.company.logicstic.service.report;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.enums.InvoiceStatus;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.entity.Invoice;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Adds up invoice revenue by customer. Revenue on invoices without a customer is kept apart. */
@Getter
@RequiredArgsConstructor
final class CustomerRevenue {

    private final String currency;
    private final Map<UUID, Share> customers = new LinkedHashMap<>();
    private BigDecimal attributed = BigDecimal.ZERO;
    private BigDecimal unlinked = BigDecimal.ZERO;
    private int revenueInvoices;
    private int invoicesWithoutCustomer;

    void add(Invoice invoice) {
        if (!InvoiceStatus.fromString(invoice.getStatus()).countsAsRevenue() || invoice.getSubtotalAmount() == null) {
            return;
        }
        CurrencyGuard.requireSameCurrency(currency, invoice.getSubtotalCurrency());
        BigDecimal revenue = invoice.getSubtotalAmount().multiply(BigDecimal.valueOf(invoice.economicSign()));
        revenueInvoices++;
        Customer customer = invoice.getCustomer();
        if (customer == null) {
            unlinked = unlinked.add(revenue);
            invoicesWithoutCustomer++;
        } else {
            attributed = attributed.add(revenue);
            customers
                    .computeIfAbsent(customer.getId(), id -> new Share(id, customer.getName()))
                    .add(revenue);
        }
    }

    @Getter
    @RequiredArgsConstructor
    static final class Share {
        private final UUID customerId;
        private final String customerName;
        private BigDecimal revenue = BigDecimal.ZERO;
        private int invoices;

        private void add(BigDecimal amount) {
            revenue = revenue.add(amount);
            invoices++;
        }
    }
}
