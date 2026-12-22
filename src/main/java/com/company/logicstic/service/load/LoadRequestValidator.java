package com.company.logicstic.service.load;

import com.company.logicstic.dto.load.LoadScheduleAware;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.validation.DeliveryAfterPickupValidator;

/** Repeats the schedule rule of the request for callers that skip bean validation. */
public final class LoadRequestValidator {

    private LoadRequestValidator() {}

    /**
     * A requested delivery must happen strictly after the requested pickup.
     * The frontend uses the same strict rule; both instants are nullable and
     * the rule only applies when both are supplied.
     */
    public static void validate(LoadScheduleAware request) {
        if (!DeliveryAfterPickupValidator.isValidSchedule(request)) {
            throw new BadRequestException(
                    "LOAD_DELIVERY_BEFORE_PICKUP", "Requested delivery must be after requested pickup");
        }
    }
}
