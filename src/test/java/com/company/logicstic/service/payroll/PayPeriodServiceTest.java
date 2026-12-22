package com.company.logicstic.service.payroll;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.payroll.PayPeriodView;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.PayPeriodRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PayPeriodServiceTest {
    final PayPeriodRepository periods = mock(PayPeriodRepository.class);
    final PayPeriodService service = new PayPeriodService(periods);

    @Test
    void createsOpenPeriodWithInclusiveOrderedDates() {
        when(periods.save(any())).thenAnswer(i -> i.getArgument(0));
        var p = service.create("JAN", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 5));
        assertEquals(
                new PayPeriodView(
                        null,
                        "JAN",
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2026, 1, 31),
                        LocalDate.of(2026, 2, 5),
                        "OPEN"),
                p);
    }

    @Test
    void rejectsDuplicateCodeAndInvalidDates() {
        var date = LocalDate.of(2026, 1, 1);
        assertThrows(BadRequestException.class, () -> service.create("JAN", date, date.minusDays(1), null));
        assertThrows(BadRequestException.class, () -> service.create("JAN", null, date, null));
        when(periods.existsByPeriodCode("JAN")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.create("JAN", date, date, null));
    }
}
