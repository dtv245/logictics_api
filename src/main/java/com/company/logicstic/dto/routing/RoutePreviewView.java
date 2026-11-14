package com.company.logicstic.dto.routing;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Read-only result of a route preview. Nothing in this payload has been persisted or applied to
 * the trip; {@code previewFingerprint} identifies the exact input set that produced it.
 */
public record RoutePreviewView(
        String previewFingerprint,
        UUID tripId,
        Long tripVersion,
        String tripStatus,
        String status,
        boolean feasible,
        boolean optimal,
        boolean searchComplete,
        String solverStatus,
        String objective,
        String provider,
        String providerProfile,
        String startSource,
        int matrixPoints,
        OffsetDateTime planningStart,
        Double capacityLbs,
        boolean capacityEvaluated,
        boolean timeWindowsEvaluated,
        List<String> limitations,
        List<StopPlan> currentOrder,
        List<StopPlan> proposedOrder,
        Totals totals,
        List<ViolationView> violations) {

    public RoutePreviewView {
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
        currentOrder = currentOrder == null ? List.of() : List.copyOf(currentOrder);
        proposedOrder = proposedOrder == null ? List.of() : List.copyOf(proposedOrder);
        violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public record StopPlan(
            UUID stopId,
            String type,
            UUID loadId,
            String currentStatus,
            int currentOrder,
            Integer proposedSequence,
            boolean locked,
            OffsetDateTime eta,
            OffsetDateTime windowStart,
            OffsetDateTime windowEnd,
            Long travelSecondsFromPrevious,
            Double distanceMetersFromPrevious) {
    }

    public record Totals(
            double distanceMeters,
            long travelSeconds,
            long waitSeconds,
            long serviceSeconds,
            OffsetDateTime estimatedCompletion) {
    }

    public record ViolationView(String code, UUID stopId, String message) {
    }
}
