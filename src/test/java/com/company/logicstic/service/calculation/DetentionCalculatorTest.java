package com.company.logicstic.service.calculation;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class DetentionCalculatorTest {

    @Spy
    private FinancialRoundingPolicy rounding = TestRoundingPolicies.standard();

    @InjectMocks
    private DetentionCalculator calculator;

    @Test
    @DisplayName("noChargeWithinFreeTime: dwell within or equal to free time incurs 0 charge")
    void noChargeWithinFreeTime() {
        assertEquals(new BigDecimal("0.00"), calculator.calculate(30, 45, 15, new BigDecimal("25"), "USD"));
        assertEquals(new BigDecimal("0.00"), calculator.calculate(45, 45, 15, new BigDecimal("25"), "USD"));
        assertEquals(new BigDecimal("0.00"), calculator.calculate(0, 45, 15, new BigDecimal("25"), "USD"));
    }

    @ParameterizedTest
    @CsvSource({
        "46,  45, 15, 25, 25.00",  // excess 1 min -> 1 block
        "60,  45, 15, 25, 25.00",  // excess 15 min -> 1 block (exact block boundary)
        "61,  45, 15, 25, 50.00",  // excess 16 min -> 2 blocks (rounds up with CEILING)
        "75,  45, 15, 25, 50.00",  // excess 30 min -> 2 blocks
        "90,  45, 15, 25, 75.00"   // excess 45 min -> 3 blocks
    })
    @DisplayName("15-minute block boundaries: CEILING rounding applies to partial blocks")
    void fifteenMinuteBlockBoundaries(long dwell, long free, long block, String rate, String expected) {
        assertEquals(new BigDecimal(expected), calculator.calculate(dwell, free, block, new BigDecimal(rate), "USD"));
    }

    @ParameterizedTest
    @CsvSource({
        "60,  60, 60, 50, 0.00",    // exact free time -> 0
        "61,  60, 60, 50, 50.00",   // excess 1 min -> 1 hourly block
        "120, 60, 60, 50, 50.00",   // excess 60 min -> 1 hourly block (exact boundary)
        "121, 60, 60, 50, 100.00",  // excess 61 min -> 2 hourly blocks
        "180, 60, 60, 50, 100.00",  // excess 120 min -> 2 hourly blocks
        "181, 60, 60, 50, 150.00"   // excess 121 min -> 3 hourly blocks
    })
    @DisplayName("60-minute (hourly) block boundaries: CEILING rounding applies to hourly detention")
    void hourlyBlockBoundaries(long dwell, long free, long block, String rate, String expected) {
        assertEquals(new BigDecimal(expected), calculator.calculate(dwell, free, block, new BigDecimal(rate), "USD"));
    }

    @Test
    @DisplayName("Zero rate returns 0.00 even with excess dwell")
    void zeroRateReturnsZeroCharge() {
        assertEquals(new BigDecimal("0.00"), calculator.calculate(120, 45, 15, BigDecimal.ZERO, "USD"));
    }

    @Test
    @DisplayName("BigDecimal scale and HALF_UP rounding for fractional block rates")
    void fractionalRateRoundingMode() {
        // 1 block * 25.125 = 25.125 -> HALF_UP gives 25.13 for USD
        assertEquals(new BigDecimal("25.13"), calculator.calculate(60, 45, 15, new BigDecimal("25.125"), "USD"));
        // 1 block * 25.124 = 25.124 -> HALF_UP gives 25.12 for USD
        assertEquals(new BigDecimal("25.12"), calculator.calculate(60, 45, 15, new BigDecimal("25.124"), "USD"));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, -10, -100})
    @DisplayName("Negative dwell minutes throws DETENTION_POLICY_INVALID")
    void negativeDwellThrows(long negativeDwell) {
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> calculator.calculate(negativeDwell, 45, 15, new BigDecimal("25"), "USD"));
        assertEquals("DETENTION_POLICY_INVALID", ex.getCode());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, -10, -100})
    @DisplayName("Negative free minutes throws DETENTION_POLICY_INVALID")
    void negativeFreeMinutesThrows(long negativeFree) {
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> calculator.calculate(60, negativeFree, 15, new BigDecimal("25"), "USD"));
        assertEquals("DETENTION_POLICY_INVALID", ex.getCode());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -15})
    @DisplayName("Non-positive block minutes throws DETENTION_POLICY_INVALID")
    void nonPositiveBlockMinutesThrows(long invalidBlock) {
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> calculator.calculate(60, 45, invalidBlock, new BigDecimal("25"), "USD"));
        assertEquals("DETENTION_POLICY_INVALID", ex.getCode());
    }

    @Test
    @DisplayName("Null or negative ratePerBlock throws DETENTION_POLICY_INVALID")
    void nullOrNegativeRateThrows() {
        assertThrows(BadRequestException.class,
                () -> calculator.calculate(60, 45, 15, null, "USD"));
        assertThrows(BadRequestException.class,
                () -> calculator.calculate(60, 45, 15, new BigDecimal("-0.01"), "USD"));
    }
}
