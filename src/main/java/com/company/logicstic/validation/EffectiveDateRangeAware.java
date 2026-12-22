package com.company.logicstic.validation;

import java.time.LocalDate;

/**
 * Common contract for requests specifying effective date ranges.
 */
public interface EffectiveDateRangeAware {
    LocalDate effectiveFrom();

    LocalDate effectiveTo();
}
