package com.company.logicstic.dto.trip;

import java.util.List;
import java.util.UUID;

/** A trip's stops after a planning change, with the trip version to send with the next change. */
public record TripStopPlanView(UUID tripId, Long tripVersion, List<TripStopView> stops) {
    public TripStopPlanView {
        stops = stops == null ? List.of() : List.copyOf(stops);
    }
}
