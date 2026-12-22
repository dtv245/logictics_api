package com.company.logicstic.service.accessorial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.dto.accessorial.DetentionCalculationRequest;
import com.company.logicstic.dto.accessorial.DetentionCalculationResult;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import com.company.logicstic.service.cost.DetentionCalculator;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DetentionCalculatorTest {

    @Spy
    private FinancialRoundingPolicy rounding = TestRoundingPolicies.standard();

    @InjectMocks
    private DetentionCalculator calculator;

    private final UUID stopId = UUID.randomUUID();
    private final OffsetDateTime baseTime = OffsetDateTime.parse("2026-06-15T08:00:00Z");

    private DetentionCalculationRequest request(
            int freeMin, int blockMin, String hourlyRate, String driverRate, String currency) {
        return new DetentionCalculationRequest(
                freeMin,
                blockMin,
                new BigDecimal(hourlyRate),
                driverRate == null ? null : new BigDecimal(driverRate),
                currency);
    }

    @Test
    @DisplayName("noChargeWhenDwellEqualsOrLessThanFreeTime: exact boundary yields 0 charge")
    void noChargeWhenDwellEqualsOrLessThanFreeTime() {
        var req = request(120, 15, "60.00", "30.00", "USD");

        // Dwell exactly equal to free time (120 min)
        DetentionCalculationResult exact = calculator.calculate(stopId, baseTime, baseTime.plusMinutes(120), req);
        assertThat(exact.dwellMinutes()).isEqualTo(120);
        assertThat(exact.excessMinutes()).isEqualTo(0);
        assertThat(exact.billableUnits()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(exact.customerAmount()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(exact.driverPayAmount()).isEqualByComparingTo(new BigDecimal("0.00"));

        // Dwell less than free time (45 min < 120 min)
        DetentionCalculationResult under = calculator.calculate(stopId, baseTime, baseTime.plusMinutes(45), req);
        assertThat(under.dwellMinutes()).isEqualTo(45);
        assertThat(under.excessMinutes()).isEqualTo(0);
        assertThat(under.customerAmount()).isEqualByComparingTo(new BigDecimal("0.00"));

        // Dwell is 0 minutes
        DetentionCalculationResult zero = calculator.calculate(stopId, baseTime, baseTime, req);
        assertThat(zero.dwellMinutes()).isEqualTo(0);
        assertThat(zero.customerAmount()).isEqualByComparingTo(new BigDecimal("0.00"));
    }

    @ParameterizedTest
    @CsvSource({
        "120, 1,  1, 15.00,  7.50", // excess 1 sec -> 1 block (15 min)
        "135, 0,  1, 15.00,  7.50", // excess exactly 15 min -> 1 block
        "135, 1,  2, 30.00, 15.00", // excess 15 min 1 sec -> 2 blocks (rounds up with CEILING)
        "150, 0,  2, 30.00, 15.00", // excess 30 min -> 2 blocks
        "151, 0,  3, 45.00, 22.50" // excess 31 min -> 3 blocks
    })
    @DisplayName("blockRounding15MinutesCeiling: 15-minute blocks round up using CEILING")
    void blockRounding15MinutesCeiling(
            int dwellMin, int extraSec, int expectedBlocks, String expectedCustomer, String expectedDriver) {
        var req = request(120, 15, "60.00", "30.00", "USD");
        OffsetDateTime departure = baseTime.plusMinutes(dwellMin).plusSeconds(extraSec);

        DetentionCalculationResult result = calculator.calculate(stopId, baseTime, departure, req);

        assertThat(result.billableUnits()).isEqualByComparingTo(BigDecimal.valueOf(expectedBlocks));
        assertThat(result.customerAmount()).isEqualByComparingTo(new BigDecimal(expectedCustomer));
        assertThat(result.driverPayAmount()).isEqualByComparingTo(new BigDecimal(expectedDriver));
    }

    @ParameterizedTest
    @CsvSource({
        "60,  1, 1,  60.00,  30.00", // excess 1 sec -> 1 hourly block
        "120, 0, 1,  60.00,  30.00", // excess 60 min -> 1 hourly block
        "120, 1, 2, 120.00,  60.00", // excess 60 min 1 sec -> 2 hourly blocks
        "180, 0, 2, 120.00,  60.00", // excess 120 min -> 2 hourly blocks
        "181, 0, 3, 180.00,  90.00" // excess 121 min -> 3 hourly blocks
    })
    @DisplayName("hourlyBlockRounding60MinutesCeiling: 60-minute blocks round up using CEILING")
    void hourlyBlockRounding60MinutesCeiling(
            int dwellMin, int extraSec, int expectedBlocks, String expectedCustomer, String expectedDriver) {
        var req = request(60, 60, "60.00", "30.00", "USD");
        OffsetDateTime departure = baseTime.plusMinutes(dwellMin).plusSeconds(extraSec);

        DetentionCalculationResult result = calculator.calculate(stopId, baseTime, departure, req);

        assertThat(result.billableUnits()).isEqualByComparingTo(BigDecimal.valueOf(expectedBlocks));
        assertThat(result.customerAmount()).isEqualByComparingTo(new BigDecimal(expectedCustomer));
        assertThat(result.driverPayAmount()).isEqualByComparingTo(new BigDecimal(expectedDriver));
    }

    @Test
    @DisplayName("consistencyBetweenBlockAndContinuousHourly: exact hour multiples yield identical results")
    void consistencyBetweenBlockAndContinuousHourly() {
        // Excess = 2 hours (120 minutes)
        OffsetDateTime departure = baseTime.plusMinutes(180); // free 60 min + 120 min excess

        var reqHourlyBlock = request(60, 60, "75.00", "40.00", "USD");
        var req15MinBlock = request(60, 15, "75.00", "40.00", "USD");
        var reqContinuous = request(60, 0, "75.00", "40.00", "USD");

        DetentionCalculationResult r60 = calculator.calculate(stopId, baseTime, departure, reqHourlyBlock);
        DetentionCalculationResult r15 = calculator.calculate(stopId, baseTime, departure, req15MinBlock);
        DetentionCalculationResult r0 = calculator.calculate(stopId, baseTime, departure, reqContinuous);

        // All three must charge for exactly 2 hours = 2 * 75.00 = 150.00 customer, 2 * 40.00 = 80.00 driver
        assertThat(r60.customerAmount()).isEqualByComparingTo(new BigDecimal("150.00"));
        assertThat(r15.customerAmount()).isEqualByComparingTo(new BigDecimal("150.00"));
        assertThat(r0.customerAmount()).isEqualByComparingTo(new BigDecimal("150.00"));

        assertThat(r60.driverPayAmount()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(r15.driverPayAmount()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(r0.driverPayAmount()).isEqualByComparingTo(new BigDecimal("80.00"));
    }

    @Test
    @DisplayName("independentStopCalculation: each stop is evaluated with its own stopId and timestamps")
    void independentStopCalculation() {
        UUID stop1 = UUID.randomUUID();
        UUID stop2 = UUID.randomUUID();
        UUID stop3 = UUID.randomUUID();

        var req = request(60, 15, "60.00", "30.00", "USD");

        // Stop 1: 90 min dwell -> excess 30 min -> 2 blocks -> $30.00
        DetentionCalculationResult res1 = calculator.calculate(stop1, baseTime, baseTime.plusMinutes(90), req);
        // Stop 2: 45 min dwell -> excess 0 min -> 0 blocks -> $0.00
        DetentionCalculationResult res2 = calculator.calculate(
                stop2, baseTime.plusHours(3), baseTime.plusHours(3).plusMinutes(45), req);
        // Stop 3: 135 min dwell -> excess 75 min -> 5 blocks -> $75.00
        DetentionCalculationResult res3 = calculator.calculate(
                stop3, baseTime.plusHours(6), baseTime.plusHours(6).plusMinutes(135), req);

        assertThat(res1.stopId()).isEqualTo(stop1);
        assertThat(res1.customerAmount()).isEqualByComparingTo(new BigDecimal("30.00"));

        assertThat(res2.stopId()).isEqualTo(stop2);
        assertThat(res2.customerAmount()).isEqualByComparingTo(new BigDecimal("0.00"));

        assertThat(res3.stopId()).isEqualTo(stop3);
        assertThat(res3.customerAmount()).isEqualByComparingTo(new BigDecimal("75.00"));
    }

    @Test
    @DisplayName(
            "negativeDwellRejected: departure before arrival throws BadRequestException DETENTION_TIMESTAMPS_INVALID")
    void negativeDwellRejected() {
        var req = request(60, 15, "60.00", "30.00", "USD");

        assertThatThrownBy(() -> calculator.calculate(stopId, baseTime, baseTime.minusSeconds(1), req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Arrival and departure in chronological order are required");

        assertThatThrownBy(() -> calculator.calculate(stopId, null, baseTime, req))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> calculator.calculate(stopId, baseTime, null, req))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("timezoneOffsetsHandledAsPhysicalInstants: offsets compared accurately across timezones")
    void timezoneOffsetsHandledAsPhysicalInstants() {
        var req = request(0, 0, "60.00", "30.00", "USD");

        // Arrival at 10:00:00Z, Departure at 18:00:00+07:00 (which is 11:00:00Z)
        OffsetDateTime arrivalUtc = OffsetDateTime.of(2026, 6, 15, 10, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime departureVn = OffsetDateTime.of(2026, 6, 15, 18, 0, 0, 0, ZoneOffset.ofHours(7));

        DetentionCalculationResult res = calculator.calculate(stopId, arrivalUtc, departureVn, req);

        // Exact physical duration is 1 hour (3600 seconds)
        assertThat(res.dwellMinutes()).isEqualTo(60);
        assertThat(res.customerAmount()).isEqualByComparingTo(new BigDecimal("60.00"));
    }

    @Test
    @DisplayName("daylightSavingTimeSpringForward: clock jump forward computes physical elapsed time")
    void daylightSavingTimeSpringForward() {
        var req = request(60, 15, "60.00", "30.00", "USD");

        // US Eastern Spring-Forward on 2026-03-08: 02:00 -> 03:00
        // Arrive at 01:30 EST (-05:00) -> UTC 06:30:00Z
        // Depart at 03:30 EDT (-04:00) -> UTC 07:30:00Z
        // Wall clock looks like 2 hours, but physical elapsed time is exactly 1 hour (60 min)!
        OffsetDateTime arrival = OffsetDateTime.of(2026, 3, 8, 1, 30, 0, 0, ZoneOffset.ofHours(-5));
        OffsetDateTime departure = OffsetDateTime.of(2026, 3, 8, 3, 30, 0, 0, ZoneOffset.ofHours(-4));

        DetentionCalculationResult res = calculator.calculate(stopId, arrival, departure, req);

        // Physical dwell = 60 minutes = exact free time -> 0 charge!
        assertThat(res.dwellMinutes()).isEqualTo(60);
        assertThat(res.excessMinutes()).isEqualTo(0);
        assertThat(res.customerAmount()).isEqualByComparingTo(new BigDecimal("0.00"));
    }

    @Test
    @DisplayName("daylightSavingTimeFallBack: clock jump backward computes physical elapsed time")
    void daylightSavingTimeFallBack() {
        var req = request(60, 15, "60.00", "30.00", "USD");

        // US Eastern Fall-Back on 2026-11-01: 02:00 -> 01:00
        // Arrive at 01:30 EDT (-04:00) -> UTC 05:30:00Z
        // Depart at 02:30 EST (-05:00) -> UTC 07:30:00Z
        // Wall clock looks like 1 hour, but physical elapsed time is exactly 2 hours (120 min)!
        OffsetDateTime arrival = OffsetDateTime.of(2026, 11, 1, 1, 30, 0, 0, ZoneOffset.ofHours(-4));
        OffsetDateTime departure = OffsetDateTime.of(2026, 11, 1, 2, 30, 0, 0, ZoneOffset.ofHours(-5));

        DetentionCalculationResult res = calculator.calculate(stopId, arrival, departure, req);

        // Physical dwell = 120 minutes -> free 60 min -> excess 60 min = 4 blocks of 15 min = $60.00
        assertThat(res.dwellMinutes()).isEqualTo(120);
        assertThat(res.excessMinutes()).isEqualTo(60);
        assertThat(res.billableUnits()).isEqualByComparingTo(new BigDecimal("4"));
        assertThat(res.customerAmount()).isEqualByComparingTo(new BigDecimal("60.00"));
    }

    @Test
    @DisplayName("currencyScaleAndValidation: formats amounts with correct currency scale")
    void currencyScaleAndValidation() {
        // JPY has scale 0
        var reqJpy = request(0, 60, "5000", "2500", "JPY");
        DetentionCalculationResult resJpy = calculator.calculate(stopId, baseTime, baseTime.plusHours(1), reqJpy);
        assertThat(resJpy.customerAmount().scale()).isEqualTo(0);
        assertThat(resJpy.customerAmount()).isEqualByComparingTo(new BigDecimal("5000"));

        // KWD has scale 3
        var reqKwd = request(0, 60, "15.250", "7.125", "KWD");
        DetentionCalculationResult resKwd = calculator.calculate(stopId, baseTime, baseTime.plusHours(1), reqKwd);
        assertThat(resKwd.customerAmount().scale()).isEqualTo(3);
        assertThat(resKwd.customerAmount()).isEqualByComparingTo(new BigDecimal("15.250"));

        // Invalid currency code throws CURRENCY_INVALID
        var reqInvalid = new DetentionCalculationRequest(0, 60, BigDecimal.TEN, null, "INVALID");
        assertThatThrownBy(() -> calculator.calculate(stopId, baseTime, baseTime.plusHours(1), reqInvalid))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("three-letter currency code is required");
    }

    @Test
    @DisplayName("negativePolicyRatesAndMinutesRejected: throws DETENTION_POLICY_INVALID")
    void negativePolicyRatesAndMinutesRejected() {
        assertThatThrownBy(() -> calculator.calculate(
                        stopId,
                        baseTime,
                        baseTime.plusHours(1),
                        new DetentionCalculationRequest(-1, 15, BigDecimal.TEN, null, "USD")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Non-negative minutes and rates are required");

        assertThatThrownBy(() -> calculator.calculate(
                        stopId,
                        baseTime,
                        baseTime.plusHours(1),
                        new DetentionCalculationRequest(60, -1, BigDecimal.TEN, null, "USD")))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> calculator.calculate(
                        stopId,
                        baseTime,
                        baseTime.plusHours(1),
                        new DetentionCalculationRequest(60, 15, new BigDecimal("-10"), null, "USD")))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> calculator.calculate(
                        stopId,
                        baseTime,
                        baseTime.plusHours(1),
                        new DetentionCalculationRequest(60, 15, BigDecimal.TEN, new BigDecimal("-5"), "USD")))
                .isInstanceOf(BadRequestException.class);
    }
}
