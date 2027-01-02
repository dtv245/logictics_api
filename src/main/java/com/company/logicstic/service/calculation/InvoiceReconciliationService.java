package com.company.logicstic.service.calculation;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.InvoiceLineItem;
import com.company.logicstic.exception.InvoiceReconciliationException;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class InvoiceReconciliationService {
    private final FinancialRoundingPolicy rounding;

    /**
     * For reports. An invoice from before the billing documents may hold one sum and no lines, which leaves
     * nothing to compare. Lines that exist must add up, and a billing document must have them.
     */
    public void reconcileForReport(Invoice invoice) {
        boolean legacyWithoutLines = invoice != null
                && invoice.getInvoicePurpose() == null
                && (invoice.getLineItems() == null || invoice.getLineItems().isEmpty());
        if (!legacyWithoutLines) {
            reconcile(invoice);
        }
    }

    public void reconcile(Invoice invoice) {
        if (invoice == null) {
            return;
        }

        BigDecimal recordedSubtotal =
                invoice.getSubtotalAmount() == null ? BigDecimal.ZERO : invoice.getSubtotalAmount();
        String currency = CurrencyGuard.normalize(invoice.getSubtotalCurrency());

        BigDecimal linesSum = BigDecimal.ZERO;
        if (invoice.getLineItems() != null && !invoice.getLineItems().isEmpty()) {
            for (InvoiceLineItem item : invoice.getLineItems()) {
                if (item.getAmountAmount() != null) {
                    CurrencyGuard.requireSameCurrency(currency, item.getAmountCurrency());
                    linesSum = linesSum.add(item.getAmountAmount());
                }
            }
        }

        BigDecimal roundedRecorded =
                rounding.money(recordedSubtotal, currency, FinancialRoundingPolicy.Boundary.INVOICE);
        BigDecimal roundedLines = rounding.money(linesSum, currency, FinancialRoundingPolicy.Boundary.INVOICE);

        if (roundedRecorded.compareTo(roundedLines) != 0) {
            throw new InvoiceReconciliationException(invoice.getId(), roundedRecorded, roundedLines);
        }
    }
}
