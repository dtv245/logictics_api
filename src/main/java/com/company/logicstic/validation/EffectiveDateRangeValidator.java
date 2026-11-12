package com.company.logicstic.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.LocalDate;

/**
 * Validates cross-field date ranges on {@link EffectiveDateRangeAware} objects,
 * mapping violations to the {@code effectiveTo} property path.
 */
public class EffectiveDateRangeValidator implements ConstraintValidator<EffectiveDateRange, EffectiveDateRangeAware> {

    /**
     * Determines whether the inclusive date range is chronological.
     * Both dates are nullable; when both are supplied, {@code to} must not precede {@code from}.
     */
    public static boolean isValidRange(LocalDate from, LocalDate to) {
        return from == null || to == null || !to.isBefore(from);
    }

    @Override
    public boolean isValid(EffectiveDateRangeAware range, ConstraintValidatorContext context) {
        if (range == null) {
            return true;
        }
        if (!isValidRange(range.effectiveFrom(), range.effectiveTo())) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("effectiveTo")
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
