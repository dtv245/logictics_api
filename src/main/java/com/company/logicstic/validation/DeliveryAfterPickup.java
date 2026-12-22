package com.company.logicstic.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Cross-field Bean Validation constraint enforcing that a requested delivery date
 * must happen strictly after the requested pickup date when both instants are provided.
 */
@Documented
@Constraint(validatedBy = DeliveryAfterPickupValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface DeliveryAfterPickup {
    String message() default "Requested delivery must be after requested pickup";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
