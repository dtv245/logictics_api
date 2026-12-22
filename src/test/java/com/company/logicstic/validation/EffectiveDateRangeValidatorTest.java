package com.company.logicstic.validation;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectiveDateRangeValidatorTest {

    @Test
    void nullDatesAreConsideredValidChronologicalRanges() {
        assertTrue(EffectiveDateRangeValidator.isValidRange(null, null));
        assertTrue(EffectiveDateRangeValidator.isValidRange(LocalDate.of(2026, 1, 1), null));
        assertTrue(EffectiveDateRangeValidator.isValidRange(null, LocalDate.of(2026, 1, 1)));
    }

    @Test
    void sameDateIsValidInclusiveRange() {
        LocalDate date = LocalDate.of(2026, 5, 1);
        assertTrue(EffectiveDateRangeValidator.isValidRange(date, date));
    }

    @Test
    void laterEndDateIsValidRange() {
        LocalDate start = LocalDate.of(2026, 5, 1);
        LocalDate end = LocalDate.of(2026, 5, 31);
        assertTrue(EffectiveDateRangeValidator.isValidRange(start, end));
    }

    @Test
    void earlierEndDateIsInvalidRange() {
        LocalDate start = LocalDate.of(2026, 5, 10);
        LocalDate end = LocalDate.of(2026, 5, 1);
        assertFalse(EffectiveDateRangeValidator.isValidRange(start, end));
    }
}
