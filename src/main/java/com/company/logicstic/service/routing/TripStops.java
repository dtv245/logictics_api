package com.company.logicstic.service.routing;

import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.routing.RoadRoutingProvider.Coordinate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** What the route planner reads from a trip stop. */
final class TripStops {

    private TripStops() {}

    /** A stop that has been started, or skipped, keeps its place in every proposal. */
    static boolean isLocked(TripStop stop) {
        return stop.getStatus() != null && !"PENDING".equalsIgnoreCase(stop.getStatus());
    }

    static boolean isPickup(TripStop stop) {
        return "PICKUP".equalsIgnoreCase(stop.getType());
    }

    static boolean isDelivery(TripStop stop) {
        return "DELIVERY".equalsIgnoreCase(stop.getType());
    }

    static UUID loadId(TripStop stop) {
        Load load = stop.getLoad();
        return load == null ? null : load.getId();
    }

    static Double weightLbs(TripStop stop) {
        Load load = stop.getLoad();
        return load == null ? null : load.getWeightLbs();
    }

    static Coordinate coordinateOf(TripStop stop) {
        Double latitude = stop.getLocationLatitude();
        Double longitude = stop.getLocationLongitude();
        if (latitude == null
                || longitude == null
                || !Coordinate.validLatitude(latitude)
                || !Coordinate.validLongitude(longitude)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ROUTE_PLAN_COORDINATES_INVALID",
                    "A trip stop has a missing or out-of-range WGS84 coordinate",
                    Map.of("stopId", String.valueOf(stop.getId())));
        }
        return new Coordinate(latitude, longitude);
    }

    /** The latest time recorded at the stop, or null when none is. */
    static OffsetDateTime lastObserved(TripStop stop) {
        OffsetDateTime latest = null;
        for (OffsetDateTime value : new OffsetDateTime[] {
            stop.getArrivedAt(), stop.getServiceStartedAt(),
            stop.getServiceCompletedAt(), stop.getDepartedAt()
        }) {
            if (value != null && (latest == null || value.isAfter(latest))) {
                latest = value;
            }
        }
        return latest;
    }

    static OffsetDateTime observedArrival(TripStop stop) {
        if (stop.getArrivedAt() != null) {
            return stop.getArrivedAt();
        }
        if (stop.getServiceStartedAt() != null) {
            return stop.getServiceStartedAt();
        }
        return lastObserved(stop);
    }

    static Long epochSecond(OffsetDateTime value) {
        return value == null ? null : value.toEpochSecond();
    }
}
