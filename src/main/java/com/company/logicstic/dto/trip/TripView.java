package com.company.logicstic.dto.trip;

import com.company.logicstic.entity.Trip;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TripView(
        UUID id,
        Long version,
        Long number,
        String name,
        Double totalDistance,
        BigDecimal plannedDistanceMiles,
        BigDecimal actualDistanceMiles,
        BigDecimal loadedMiles,
        BigDecimal emptyMiles,
        String status,
        OffsetDateTime dispatchedAt,
        OffsetDateTime completedAt,
        OffsetDateTime cancelledAt,
        OffsetDateTime createdAt,
        UUID truckId,
        String truckNumber) {
    public static TripView from(Trip t) {
        return new TripView(
                t.getId(),
                t.getVersion(),
                t.getNumber(),
                t.getName(),
                t.getTotalDistance(),
                t.getPlannedDistanceMiles(),
                t.getActualDistanceMiles(),
                t.getLoadedMiles(),
                t.getEmptyMiles(),
                t.getStatus(),
                t.getDispatchedAt(),
                t.getCompletedAt(),
                t.getCancelledAt(),
                t.getCreatedAt(),
                t.getTruck() != null ? t.getTruck().getId() : null,
                t.getTruck() != null ? t.getTruck().getNumber() : null);
    }
}
