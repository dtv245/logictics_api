package com.company.logicstic.service.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Payment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReceivablesAgingTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final ReceivablesAging aging = new ReceivablesAging("USD", TODAY, ZoneOffset.UTC);

    @Test
    void whatIsOwedIsTheTotalMinusSettledPaymentsWhateverTheStatusSays() {
        aging.add(invoice("PAID", "100", TODAY), payments("PENDING", "100", "COMPLETED", "30"));

        assertThat(aging.getOutstanding()).isEqualByComparingTo("70");
        assertThat(aging.getStatusPaymentMismatches()).isEqualTo(1);
        assertThat(aging.getSettledPayments()).isEqualTo(1);
        assertThat(aging.getNotSettledPayments()).isEqualTo(1);
    }

    @Test
    void anOverpaidInvoiceDoesNotLowerWhatOthersOwe() {
        aging.add(invoice("PAID", "100", TODAY), payments("COMPLETED", "150"));
        aging.add(invoice("SENT", "40", TODAY), List.of());

        assertThat(aging.getOutstanding()).isEqualByComparingTo("40");
        assertThat(aging.getOverpaidInvoices()).isEqualTo(1);
        assertThat(aging.getOpenInvoices()).isEqualTo(1);
    }

    @Test
    void openInvoicesAreGroupedByTheDaysSinceTheyWereDue() {
        for (int daysLate : new int[] {0, 1, 30, 31, 60, 61, 90, 91}) {
            aging.add(invoice("SENT", "10", TODAY.minusDays(daysLate)), List.of());
        }
        aging.add(invoice("SENT", "10", null), List.of());

        assertThat(aging.getBuckets().keySet())
                .containsExactly("current", "days1To30", "days31To60", "days61To90", "over90", "noDueDate");
        assertThat(aging.getBuckets().values())
                .extracting(ReceivablesAging.Bucket::getInvoices)
                .containsExactly(1, 2, 2, 2, 1, 1);
        assertThat(aging.getOverdue()).isEqualByComparingTo("70");
        assertThat(aging.getInvoicesWithoutDueDate()).isEqualTo(1);
    }

    @Test
    void creditNotesAndInvoicesWithTheWrongSignAreLeftOutAndCounted() {
        Invoice credit = invoice("SENT", "50", TODAY);
        credit.setInvoicePurpose("CREDIT");
        credit.setEconomicSign(-1);
        Invoice wrongSign = invoice("SENT", "50", TODAY);
        wrongSign.setInvoicePurpose("PRIMARY");
        wrongSign.setEconomicSign(-1);

        aging.add(credit, List.of());
        aging.add(wrongSign, List.of());

        assertThat(aging.getOutstanding()).isZero();
        assertThat(aging.getCreditNotesExcluded()).isEqualTo(1);
        assertThat(aging.getInvalidEconomicSignsExcluded()).isEqualTo(1);
    }

    private static Invoice invoice(String status, String total, LocalDate dueDate) {
        Invoice invoice = new Invoice();
        invoice.setStatus(status);
        invoice.setTotalAmount(new BigDecimal(total));
        invoice.setTotalCurrency("USD");
        invoice.setDueDate(dueDate == null ? null : OffsetDateTime.parse(dueDate + "T00:00:00Z"));
        return invoice;
    }

    private static List<Payment> payments(String... statusesAndAmounts) {
        Payment[] payments = new Payment[statusesAndAmounts.length / 2];
        for (int i = 0; i < payments.length; i++) {
            payments[i] = new Payment();
            payments[i].setStatus(statusesAndAmounts[2 * i]);
            payments[i].setAmountAmount(new BigDecimal(statusesAndAmounts[2 * i + 1]));
            payments[i].setAmountCurrency("USD");
        }
        return Arrays.asList(payments);
    }
}
