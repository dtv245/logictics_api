package com.company.logicstic.validation;

import com.company.logicstic.dto.load.LoadScheduleAware;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.OffsetDateTime;

/**
 * Evaluates the cross-field constraint on {@link LoadScheduleAware} objects,
 * mapping violations to the {@code requestedDeliveryDate} property path.
 */
public class DeliveryAfterPickupValidator implements ConstraintValidator<DeliveryAfterPickup, LoadScheduleAware> {

    /**
     * Determines whether the requested schedule is valid.
     * Both instants are nullable; when both are supplied, delivery must be strictly after pickup.
     */
    public static boolean isValidSchedule(LoadScheduleAware schedule) {
        if (schedule == null) {
            return true;
        }
        OffsetDateTime pickup = schedule.requestedPickupDate();
        OffsetDateTime delivery = schedule.requestedDeliveryDate();
        return pickup == null || delivery == null || delivery.isAfter(pickup);
    }

    @Override
    public boolean isValid(LoadScheduleAware schedule, ConstraintValidatorContext context) {
        if (!isValidSchedule(schedule)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("requestedDeliveryDate")
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
