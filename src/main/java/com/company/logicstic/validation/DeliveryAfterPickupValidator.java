package com.company.logicstic.validation;

import com.company.logicstic.dto.load.LoadScheduleAware;
import com.company.logicstic.service.load.LoadRequestValidator;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Evaluates the cross-field constraint on {@link LoadScheduleAware} objects,
 * mapping violations to the {@code requestedDeliveryDate} property path.
 */
public class DeliveryAfterPickupValidator implements ConstraintValidator<DeliveryAfterPickup, LoadScheduleAware> {

    @Override
    public boolean isValid(LoadScheduleAware schedule, ConstraintValidatorContext context) {
        if (schedule == null) {
            return true;
        }
        if (!LoadRequestValidator.isValidSchedule(schedule)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("requestedDeliveryDate")
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
