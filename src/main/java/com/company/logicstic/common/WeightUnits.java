package com.company.logicstic.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Loads store their weight in pounds, trucks their capacity in kilograms. The two are compared only
 * through this class.
 */
public final class WeightUnits {

    private static final BigDecimal KILOGRAMS_PER_POUND = new BigDecimal("0.45359237");

    private WeightUnits() {}

    /** To 10 g: the load form sends kilograms as pounds with two decimals, so this gives back what was typed. */
    public static BigDecimal toKilograms(double pounds) {
        return BigDecimal.valueOf(pounds).multiply(KILOGRAMS_PER_POUND).setScale(2, RoundingMode.HALF_UP);
    }

    /** To 0.01 lb, the precision of the stored load weights. */
    public static double toPounds(int kilograms) {
        return BigDecimal.valueOf(kilograms)
                .divide(KILOGRAMS_PER_POUND, 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /** Whether a load is too heavy for a truck. An unknown weight or capacity is not. */
    public static boolean exceeds(Double loadPounds, Integer capacityKilograms) {
        return loadPounds != null
                && capacityKilograms != null
                && toKilograms(loadPounds).compareTo(BigDecimal.valueOf(capacityKilograms)) > 0;
    }
}
