package com.company.logicstic.service.payroll;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.entity.AccessorialCharge;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripDriverAssignment;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccessorialDriverPayCalculatorTest {

    @Mock
    private TripDriverAssignmentRepository assignments;

    @Mock
    private TripStopRepository stops;

    @Spy
    private FinancialRoundingPolicy rounding = TestRoundingPolicies.standard();

    @InjectMocks
    private AccessorialDriverPayCalculator calculator;

    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = from.plusDays(30);

    private AccessorialCharge charge() {
        var c = new AccessorialCharge();
        c.setId(UUID.randomUUID());
        c.setStatus("APPROVED");
        c.setCurrency("USD");
        c.setOccurredAt(OffsetDateTime.parse("2026-01-15T12:00:00Z"));
        c.setDriverPayAmount(new BigDecimal("25"));
        c.setCustomerAmount(new BigDecimal("999"));
        var trip = new Trip();
        trip.setId(UUID.randomUUID());
        c.setTrip(trip);
        return c;
    }

    private TripDriverAssignment assignment(AccessorialCharge c, UUID driver) {
        var a = new TripDriverAssignment();
        a.setId(UUID.randomUUID());
        a.setTrip(c.getTrip());
        var d = new Employee();
        d.setId(driver);
        a.setDriver(d);
        a.setEffectiveFrom(c.getOccurredAt().minusHours(1));
        a.setEffectiveTo(c.getOccurredAt().plusHours(1));
        return a;
    }

    @Test
    @DisplayName("Approved charge pays proven historical recipient driver with correct allocation rounding")
    void approvedAmountUsesProvenHistoricalRecipientNotCustomerAmount() {
        var c = charge();
        var driver = UUID.randomUUID();
        var a = assignment(c, driver);
        when(assignments.findByTripIdOrderByEffectiveFromDesc(c.getTrip().getId()))
                .thenReturn(List.of(a));

        var r = calculator.calculate(c, driver, from, to, "USD").orElseThrow();
        assertEquals(new BigDecimal("25.00"), r.amount());
        assertEquals(new BigDecimal("25"), r.driverPayAmount());
        assertEquals(c.getId(), r.chargeId());
        assertEquals(List.of(a.getId()), r.assignmentIds());
        assertEquals("USD", r.currency());
        assertTrue(calculator.calculate(c, UUID.randomUUID(), from, to, "USD").isEmpty());
    }

    @Test
    @DisplayName("CurrencyMismatchException thrown when charge currency differs from settlement currency")
    void currencyMismatchThrowsException() {
        var c = charge();
        var driver = UUID.randomUUID();
        var a = assignment(c, driver);
        when(assignments.findByTripIdOrderByEffectiveFromDesc(c.getTrip().getId()))
                .thenReturn(List.of(a));

        c.setCurrency("VND");
        assertThrows(CurrencyMismatchException.class, () -> calculator.calculate(c, driver, from, to, "USD"));

        c.setCurrency("EUR");
        assertThrows(CurrencyMismatchException.class, () -> calculator.calculate(c, driver, from, to, "USD"));
    }

    @Test
    @DisplayName("Null or negative driverPayAmount throws ACCESSORIAL_PAY_VALIDATION_REQUIRED")
    void nullOrNegativeDriverPayAmountThrows() {
        var c = charge();
        var driver = UUID.randomUUID();

        c.setDriverPayAmount(null);
        BadRequestException exNull =
                assertThrows(BadRequestException.class, () -> calculator.calculate(c, driver, from, to, "USD"));
        assertEquals("ACCESSORIAL_PAY_VALIDATION_REQUIRED", exNull.getCode());

        c.setDriverPayAmount(new BigDecimal("-0.01"));
        BadRequestException exNeg =
                assertThrows(BadRequestException.class, () -> calculator.calculate(c, driver, from, to, "USD"));
        assertEquals("ACCESSORIAL_PAY_VALIDATION_REQUIRED", exNeg.getCode());
    }

    @Test
    @DisplayName("Zero driverPayAmount returns Optional.empty() without error")
    void zeroDriverPayAmountReturnsEmpty() {
        var c = charge();
        var driver = UUID.randomUUID();
        c.setDriverPayAmount(BigDecimal.ZERO);
        assertTrue(calculator.calculate(c, driver, from, to, "USD").isEmpty());
    }

    @Test
    @DisplayName("BigDecimal rounding: HALF_UP allocation rounding handles fractional amounts")
    void fractionalAmountRoundingAllocationBoundary() {
        var c = charge();
        var driver = UUID.randomUUID();
        var a = assignment(c, driver);
        when(assignments.findByTripIdOrderByEffectiveFromDesc(c.getTrip().getId()))
                .thenReturn(List.of(a));

        c.setDriverPayAmount(new BigDecimal("25.555"));
        var r1 = calculator.calculate(c, driver, from, to, "USD").orElseThrow();
        assertEquals(new BigDecimal("25.56"), r1.amount());

        c.setDriverPayAmount(new BigDecimal("25.554"));
        var r2 = calculator.calculate(c, driver, from, to, "USD").orElseThrow();
        assertEquals(new BigDecimal("25.55"), r2.amount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PENDING", "REJECTED", "VOID"})
    @DisplayName("Non-approved charges return Optional.empty()")
    void nonApprovedStatusReturnsEmpty(String status) {
        var c = charge();
        c.setStatus(status);
        assertTrue(calculator.calculate(c, UUID.randomUUID(), from, to, "USD").isEmpty());
    }

    @Test
    @DisplayName("Case-insensitive approved status is accepted")
    void caseInsensitiveApprovedStatusAccepted() {
        var c = charge();
        c.setStatus("approved");
        var driver = UUID.randomUUID();
        var a = assignment(c, driver);
        when(assignments.findByTripIdOrderByEffectiveFromDesc(c.getTrip().getId()))
                .thenReturn(List.of(a));

        assertTrue(calculator.calculate(c, driver, from, to, "USD").isPresent());
    }

    @Test
    @DisplayName("Date boundary tests: exact start and end dates included; outside dates excluded")
    void dateBoundariesRespected() {
        var c = charge();
        var driver = UUID.randomUUID();
        var a = assignment(c, driver);
        when(assignments.findByTripIdOrderByEffectiveFromDesc(c.getTrip().getId()))
                .thenReturn(List.of(a));

        // Exactly on 'from' date at midnight UTC
        c.setOccurredAt(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        a.setEffectiveFrom(c.getOccurredAt().minusHours(1));
        a.setEffectiveTo(c.getOccurredAt().plusHours(1));
        assertTrue(calculator.calculate(c, driver, from, to, "USD").isPresent());

        // Exactly on 'to' date at 23:59:59Z
        c.setOccurredAt(OffsetDateTime.parse("2026-01-31T23:59:59Z"));
        a.setEffectiveFrom(c.getOccurredAt().minusHours(1));
        a.setEffectiveTo(c.getOccurredAt().plusHours(1));
        assertTrue(calculator.calculate(c, driver, from, to, "USD").isPresent());

        // 1 second before 'from'
        c.setOccurredAt(OffsetDateTime.parse("2025-12-31T23:59:59Z"));
        assertTrue(calculator.calculate(c, driver, from, to, "USD").isEmpty());

        // 1 day after 'to'
        c.setOccurredAt(OffsetDateTime.parse("2026-02-01T00:00:00Z"));
        assertTrue(calculator.calculate(c, driver, from, to, "USD").isEmpty());
    }

    @Test
    @DisplayName("Missing occurredAt throws ACCESSORIAL_PAY_VALIDATION_REQUIRED")
    void missingOccurredAtThrows() {
        var c = charge();
        c.setOccurredAt(null);
        BadRequestException ex = assertThrows(
                BadRequestException.class, () -> calculator.calculate(c, UUID.randomUUID(), from, to, "USD"));
        assertEquals("ACCESSORIAL_PAY_VALIDATION_REQUIRED", ex.getCode());
    }

    @Test
    @DisplayName("Ambiguous driver assignment (multiple active drivers) fails closed")
    void ambiguousDriversFailClosed() {
        var c = charge();
        var driver = UUID.randomUUID();
        var a1 = assignment(c, driver);
        var a2 = assignment(c, UUID.randomUUID());
        when(assignments.findByTripIdOrderByEffectiveFromDesc(c.getTrip().getId()))
                .thenReturn(List.of(a1, a2));

        BadRequestException ex =
                assertThrows(BadRequestException.class, () -> calculator.calculate(c, driver, from, to, "USD"));
        assertEquals("ACCESSORIAL_PAY_VALIDATION_REQUIRED", ex.getCode());
    }
}
