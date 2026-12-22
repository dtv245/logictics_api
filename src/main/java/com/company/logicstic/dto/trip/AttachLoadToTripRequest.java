package com.company.logicstic.dto.trip;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Puts a load on a trip: a PICKUP stop at the load's origin and a DELIVERY stop at its destination,
 * appended after the trip's current stops.
 */
public record AttachLoadToTripRequest(
        @NotNull UUID loadId,

        @Schema(description = "Earliest pickup; defaults to the load's requestedPickupDate")
        OffsetDateTime pickupAppointmentStart,

        OffsetDateTime pickupAppointmentEnd,
        OffsetDateTime deliveryAppointmentStart,

        @Schema(description = "Latest delivery; defaults to the load's requestedDeliveryDate")
        OffsetDateTime deliveryAppointmentEnd,

        @Schema(description = "The trip version the caller read") @NotNull @PositiveOrZero
        Long expectedVersion) {}
