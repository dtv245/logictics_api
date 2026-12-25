package com.company.logicstic.service.trip;

import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripStopRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Keeps loads in step with the trip they are on. A load has no truck of its own: it shows the trip's
 * truck and is ASSIGNED while it is on a trip (BR-LOAD-02), and it is on one open trip at most
 * (BR-LOAD-03).
 */
@Component
@RequiredArgsConstructor
public class TripLoads {

    private static final Set<String> CLOSED_TRIP = Set.of("COMPLETED", "CANCELLED");
    private static final Set<String> FINAL_LOAD = Set.of("DELIVERED", "COMPLETED", "CANCELLED");
    private static final Set<String> BEFORE_ASSIGNED = Set.of("DRAFT", "OPEN", "PENDING");

    private final TripStopRepository stops;
    private final LoadRepository loads;

    /** The open trip a load is on, if any. */
    public Optional<Trip> openTripOf(UUID loadId) {
        return stops.findWithTripByLoadIdOrderByOrderAsc(loadId).stream()
                .map(TripStop::getTrip)
                .filter(TripLoads::isOpen)
                .findFirst();
    }

    /** The load joins an open trip and gets its truck, or none while the trip has none. */
    void join(Load load, Trip trip) {
        load.setAssignedTruck(trip.getTruck());
        if (isOneOf(load.getStatus(), BEFORE_ASSIGNED)) {
            load.setStatus("ASSIGNED");
        }
        loads.save(load);
    }

    /** The load left its trip and waits for another one, without a truck. */
    void leave(Load load) {
        if (!isFinal(load)) {
            load.setAssignedTruck(null);
            load.setStatus("DRAFT");
            loads.save(load);
        }
    }

    /**
     * Call after a trip got another truck, was cancelled or was opened again. An open trip hands its
     * truck to its loads, a cancelled one lets go of the loads it has not started on, and a completed
     * one leaves them as they are.
     */
    public void sync(Trip trip) {
        List<TripStop> plan = stops.findByTripIdOrderByOrderAsc(trip.getId());
        List<Load> onTrip = plan.stream()
                .map(TripStop::getLoad)
                .filter(load -> !isFinal(load))
                .distinct()
                .toList();
        if (isOpen(trip)) {
            onTrip.forEach(load -> requireOnNoOtherTrip(load, trip));
            if (trip.getTruck() != null && !onTrip.isEmpty()) {
                TripTruckRules.requireCanCarry(trip.getTruck(), plan);
            }
            onTrip.forEach(load -> join(load, trip));
        } else if (isOneOf(trip.getStatus(), Set.of("CANCELLED"))) {
            Set<Load> started = plan.stream()
                    .filter(stop -> !isPending(stop))
                    .map(TripStop::getLoad)
                    .collect(Collectors.toSet());
            onTrip.stream().filter(load -> !started.contains(load)).forEach(this::leave);
        }
    }

    /** What a trip's loads depend on. Unchanged by an update means there is nothing to {@link #sync}. */
    static String stateForLoads(Trip trip) {
        return isOpen(trip)
                ? "OPEN " + (trip.getTruck() == null ? "" : trip.getTruck().getId())
                : trip.getStatus().toUpperCase(Locale.ROOT);
    }

    static boolean isOpen(Trip trip) {
        return !isOneOf(trip.getStatus(), CLOSED_TRIP);
    }

    static boolean isFinal(Load load) {
        return isOneOf(load.getStatus(), FINAL_LOAD);
    }

    static boolean isPending(TripStop stop) {
        return stop.getStatus() == null || isOneOf(stop.getStatus(), Set.of("PENDING"));
    }

    static boolean isOneOf(String status, Set<String> values) {
        return status != null && values.contains(status.toUpperCase(Locale.ROOT));
    }

    /** Only a trip that was opened again can fail this: its loads may have moved to another one meanwhile. */
    private void requireOnNoOtherTrip(Load load, Trip trip) {
        openTripOf(load.getId())
                .filter(other -> !other.getId().equals(trip.getId()))
                .ifPresent(other -> {
                    throw onAnotherTrip(load, other);
                });
    }

    static ApiException onAnotherTrip(Load load, Trip other) {
        return new ApiException(
                HttpStatus.CONFLICT,
                "LOAD_ON_ANOTHER_TRIP",
                "The load is already on another open trip",
                Map.of("loadId", load.getId(), "tripId", other.getId()));
    }
}
