package com.company.logicstic.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class WeightUnitsTest {

    @Test
    void aWeightTypedInKilogramsComesBackUnchangedAfterItsTripThroughPounds() {
        // What the load form sends for 10,000 kg, 2,500 kg and 1,234.56 kg.
        assertEquals(new BigDecimal("10000.00"), WeightUnits.toKilograms(22046.23));
        assertEquals(new BigDecimal("2500.00"), WeightUnits.toKilograms(5511.56));
        assertEquals(new BigDecimal("1234.56"), WeightUnits.toKilograms(2721.74));
        assertEquals(22046.23, WeightUnits.toPounds(10_000));
    }

    @Test
    void aTwentyTonneTruckCarriesTwentyTonnesAndNotMore() {
        assertFalse(WeightUnits.exceeds(22046.23, 20_000)); // 10 t: refused while pounds were compared with kilograms
        assertFalse(WeightUnits.exceeds(44092.45, 20_000)); // exactly 20 t
        assertTrue(WeightUnits.exceeds(44114.50, 20_000)); // 20,010 kg
    }

    @Test
    void anUnknownWeightOrCapacityIsNotTooHeavy() {
        assertFalse(WeightUnits.exceeds(null, 20_000));
        assertFalse(WeightUnits.exceeds(44114.50, null));
    }
}
