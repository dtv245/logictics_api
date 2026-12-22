package com.company.logicstic.dto.load;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Pickup and delivery ETA of a load, from its trip's ETA. When {@code available} is false,
 * {@code unavailableReason} says why: LOAD_NOT_ON_TRIP, or the routing failure code
 * (for example ROUTE_PROVIDER_NOT_CONFIGURED).
 */
public record LoadEtaView(
        UUID loadId,
        UUID tripId,
        boolean available,
        String unavailableReason,
        OffsetDateTime computedAt,
        OffsetDateTime pickupEta,
        String pickupEtaSource,
        OffsetDateTime deliveryEta,
        String deliveryEtaSource,
        Long deliveryLateMinutes,
        List<String> limitations) {

    public LoadEtaView {
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }
}
