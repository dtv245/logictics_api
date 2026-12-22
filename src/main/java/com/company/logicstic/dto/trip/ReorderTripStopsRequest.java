package com.company.logicstic.dto.trip;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.List;
import java.util.UUID;

/**
 * The trip's full stop order. Stops that already started (not PENDING) must stay first, in their
 * current order; every pickup of a load must come before its delivery. A route-preview's
 * {@code proposedOrder} stop ids with its {@code tripVersion} can be sent as is.
 */
public record ReorderTripStopsRequest(
        @Schema(description = "Every stop id of the trip, in the new order")
        @NotEmpty List<@NotNull UUID> stopIds,
        @Schema(description = "The trip version the caller read")
        @NotNull @PositiveOrZero Long expectedVersion
) {}
