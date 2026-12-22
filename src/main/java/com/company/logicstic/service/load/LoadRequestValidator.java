package com.company.logicstic.service.load;

import com.company.logicstic.dto.load.LoadScheduleAware;
import com.company.logicstic.exception.BadRequestException;

import java.time.OffsetDateTime;

/**
 * Cross-field rules for load schedules.
 *
 * <p>Field-level rules stay on request DTO annotations.
 * This class provides direct validation logic and supports the
 * {@link com.company.logicstic.validation.DeliveryAfterPickup} bean validation constraint.</p>
 */
public final class LoadRequestValidator {

    private LoadRequestValidator() {
    }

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

    /**
     * A requested delivery must happen strictly after the requested pickup.
     * The frontend uses the same strict rule; both instants are nullable and
     * the rule only applies when both are supplied.
     */
    public static void validate(LoadScheduleAware request) {
        if (!isValidSchedule(request)) {
            throw new BadRequestException(
                    "LOAD_DELIVERY_BEFORE_PICKUP",
                    "Requested delivery must be after requested pickup");
        }
    }
}
