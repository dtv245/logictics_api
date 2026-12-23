package com.company.logicstic.service.trip;

import com.company.logicstic.dto.trip.AttachLoadToTripRequest;
import com.company.logicstic.dto.trip.CreateTripRequest;
import com.company.logicstic.dto.trip.TripView;
import com.company.logicstic.dto.trip.UpdateTripRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives a load to a truck by putting it on a trip of that truck, with the commands a dispatcher uses.
 * An approved AI suggestion has no other way to assign a truck (BR-AI-01).
 */
@Service
@RequiredArgsConstructor
public class TripPlacementService {

    private final TripRepository trips;
    private final TripStopRepository stops;
    private final TripDriverAssignmentRepository assignments;
    private final TripLoads tripLoads;
    private final TripService tripService;
    private final TripStopPlanningService planning;
    private final Clock clock;

    /** Whether the truck is driving a trip right now. */
    public boolean isUnderWay(Truck truck) {
        return !trips.findTruckIdsUnderWay(List.of(truck.getId())).isEmpty();
    }

    /** Whether the truck's main driver is needed on a trip of another truck while the load runs. */
    public boolean isDriverElsewhere(Load load, Truck truck) {
        if (truck.getMainDriver() == null) {
            return false;
        }
        return assignments.existsWithAnotherTruck(
                truck.getMainDriver().getId(),
                truck.getId(),
                tripLoads.openTripOf(load.getId()).map(Trip::getId).orElse(null),
                load.getRequestedPickupDate() != null ? load.getRequestedPickupDate() : OffsetDateTime.now(clock),
                load.getRequestedDeliveryDate());
    }

    /**
     * Uses the load's own trip when that has no truck yet, else a trip this truck is planned for on the
     * same days, else a new trip.
     *
     * @return the trip the load is on now
     */
    @Transactional
    public UUID place(Load load, Truck truck) {
        Optional<Trip> own = tripLoads.openTripOf(load.getId()).filter(trip -> trip.getTruck() == null);
        if (own.isPresent()) {
            Trip trip = own.get();
            tripService.update(
                    trip.getId(),
                    new UpdateTripRequest(
                            trip.getVersion(),
                            trip.getName(),
                            trip.getTotalDistance(),
                            trip.getStatus(),
                            truck.getId()));
            return trip.getId();
        }
        TripView trip = trips.findPlannedByTruckId(truck.getId()).stream()
                .filter(planned -> isOnTheSameDays(stops.findByTripIdOrderByOrderAsc(planned.getId()), load))
                .findFirst()
                .map(TripView::from)
                .orElseGet(() -> tripService.create(new CreateTripRequest(
                        load.getName(),
                        load.getDistance() == null ? 0.0 : load.getDistance(),
                        "PLANNED",
                        truck.getId())));
        planning.attachLoad(
                trip.id(), new AttachLoadToTripRequest(load.getId(), null, null, null, null, trip.version()));
        return trip.id();
    }

    /** True as well when a time is missing: the truck may then be needed for both at once. */
    private static boolean isOnTheSameDays(List<TripStop> plan, Load load) {
        List<OffsetDateTime> times = plan.stream()
                .flatMap(stop -> Stream.of(stop.getAppointmentStart(), stop.getAppointmentEnd()))
                .filter(Objects::nonNull)
                .sorted()
                .toList();
        if (times.isEmpty()) {
            return true;
        }
        OffsetDateTime pickup = load.getRequestedPickupDate();
        OffsetDateTime delivery = load.getRequestedDeliveryDate();
        return (pickup == null || !pickup.isAfter(times.getLast()))
                && (delivery == null || !delivery.isBefore(times.getFirst()));
    }
}
