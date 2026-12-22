package com.company.logicstic.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Cross-field Bean Validation constraint enforcing that effectiveTo must not precede effectiveFrom
 * when both inclusive dates are provided.
 */
@Documented
@Constraint(validatedBy = EffectiveDateRangeValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface EffectiveDateRange {
    String message() default "Effective end date must not precede effective start date";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
