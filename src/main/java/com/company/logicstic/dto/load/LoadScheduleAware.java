package com.company.logicstic.dto.load;

import java.time.OffsetDateTime;

/**
 * Common contract for load requests specifying requested pickup and delivery dates.
 */
public interface LoadScheduleAware {
    OffsetDateTime requestedPickupDate();

    OffsetDateTime requestedDeliveryDate();
}
