package com.company.logicstic.dto.trip;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Estimated arrival at each stop of a trip in its saved order. Started stops report their recorded
 * time ({@code ACTUAL}); pending stops are routed by road ({@code ROUTED}) from the last started stop,
 * else the truck's location, else the first pending stop (limitation START_LOCATION_INFERRED).
 */
public record TripEtaView(
        UUID tripId,
        String tripStatus,
        OffsetDateTime computedAt,
        String provider,
        String providerProfile,
        String startSource,
        int serviceMinutesPerStop,
        List<String> limitations,
        List<StopEta> stops) {

    public TripEtaView {
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
        stops = stops == null ? List.of() : List.copyOf(stops);
    }

    /**
     * @param etaSource   ACTUAL (recorded), ROUTED (estimated) or UNAVAILABLE (no route)
     * @param lateMinutes minutes past appointmentEnd; null when the stop has no appointmentEnd or no eta
     */
    public record StopEta(
            UUID stopId,
            UUID loadId,
            String type,
            Integer order,
            String status,
            String etaSource,
            OffsetDateTime eta,
            OffsetDateTime appointmentStart,
            OffsetDateTime appointmentEnd,
            Long lateMinutes,
            Long travelSecondsFromPrevious,
            Double distanceMetersFromPrevious) {
    }
}
