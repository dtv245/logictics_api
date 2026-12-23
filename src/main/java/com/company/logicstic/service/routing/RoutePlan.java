package com.company.logicstic.service.routing;

import com.company.logicstic.common.WeightUnits;
import com.company.logicstic.dto.routing.RouteObjective;
import com.company.logicstic.dto.routing.RoutePreviewRequest;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.integration.routing.RoadRoutingProvider.Coordinate;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * What one preview plans with: the locked and the pending stops of the trip, where and when the
 * truck starts, and the options of the request. Planning adds to {@code limitations} whatever it
 * had to assume or leave out.
 */
record RoutePlan(
        Trip trip,
        List<TripStop> stops,
        List<TripStop> locked,
        List<TripStop> pending,
        Coordinate start,
        String startSource,
        OffsetDateTime planningStart,
        RouteObjective objective,
        boolean respectWindows,
        int serviceSeconds,
        List<String> limitations) {

    static RoutePlan of(Trip trip, List<TripStop> stops, RoutePreviewRequest request, Clock clock) {
        RoutePreviewRequest options = request == null ? new RoutePreviewRequest(null, null, null, null) : request;
        List<TripStop> locked = stops.stream().filter(TripStops::isLocked).toList();
        List<TripStop> pending =
                stops.stream().filter(stop -> !TripStops.isLocked(stop)).toList();
        List<String> limitations = new ArrayList<>();
        Truck truck = trip.getTruck();
        Coordinate start;
        String startSource;
        if (!locked.isEmpty()) {
            start = TripStops.coordinateOf(locked.getLast());
            startSource = "LAST_LOCKED_STOP";
        } else if (hasUsableLocation(truck)) {
            start = new Coordinate(truck.getCurrentLocationLatitude(), truck.getCurrentLocationLongitude());
            startSource = "TRUCK_LOCATION";
        } else {
            start = TripStops.coordinateOf(pending.getFirst());
            startSource = "FIRST_PENDING_STOP";
            limitations.add("START_LOCATION_INFERRED");
        }
        return new RoutePlan(
                trip,
                stops,
                locked,
                pending,
                start,
                startSource,
                planningStart(options.departureAt(), locked, clock),
                options.objective() == null ? RouteObjective.MIN_DURATION : options.objective(),
                options.respectTimeWindows() == null || options.respectTimeWindows(),
                options.serviceMinutesPerStop() == null ? 0 : options.serviceMinutesPerStop() * 60,
                limitations);
    }

    /** The requested departure or now, but not before the last locked stop was left. */
    private static OffsetDateTime planningStart(OffsetDateTime departureAt, List<TripStop> locked, Clock clock) {
        OffsetDateTime start = departureAt == null
                ? OffsetDateTime.now(clock)
                : departureAt.toInstant().atOffset(ZoneOffset.UTC);
        start = start.truncatedTo(ChronoUnit.SECONDS);
        OffsetDateTime lastObserved = locked.isEmpty() ? null : TripStops.lastObserved(locked.getLast());
        return lastObserved != null && lastObserved.isAfter(start)
                ? lastObserved.truncatedTo(ChronoUnit.SECONDS)
                : start;
    }

    private static boolean hasUsableLocation(Truck truck) {
        return truck != null
                && truck.getCurrentLocationLatitude() != null
                && truck.getCurrentLocationLongitude() != null
                && Coordinate.validLatitude(truck.getCurrentLocationLatitude())
                && Coordinate.validLongitude(truck.getCurrentLocationLongitude());
    }

    /** In pounds, like the load weights. Null without a truck, or for a truck whose capacity is not known. */
    Double capacityLbs() {
        Truck truck = trip.getTruck();
        return truck == null || truck.getVehicleCapacity() == null
                ? null
                : WeightUnits.toPounds(truck.getVehicleCapacity());
    }

    /** Each stored weight is rounded to 0.01 lb, so a truck filled to the kilogram may read this much over. */
    double weightTolerance() {
        return stops.size() * 0.005;
    }
}
