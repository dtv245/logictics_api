package com.company.logicstic.service.routing;

import com.company.logicstic.dto.load.LoadEtaView;
import com.company.logicstic.dto.trip.TripEtaView;
import com.company.logicstic.dto.trip.TripEtaView.StopEta;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.routing.DistanceMatrix;
import com.company.logicstic.integration.routing.RoadRoutingProvider.Coordinate;
import com.company.logicstic.integration.routing.RoutingProperties;
import com.company.logicstic.integration.routing.RoutingUnavailableException;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ETA source for trips and loads. Stops are taken in their saved order (not an optimised one):
 * started stops report their recorded time, pending stops get a road-routed arrival with
 * appointment-window waits and a uniform service time. The database is read in a short read-only
 * transaction; routing runs after it, with no transaction or connection held.
 */
@Service
public class TripEtaService {

    static final String ACTUAL = "ACTUAL";
    static final String ROUTED = "ROUTED";
    static final String UNAVAILABLE = "UNAVAILABLE";
    private static final Set<String> CLOSED_TRIP_STATUSES = Set.of("COMPLETED", "CANCELLED");
    private static final int MAX_SERVICE_MINUTES = 240;

    private final TripRepository trips;
    private final TripStopRepository stops;
    private final LoadRepository loads;
    private final DistanceMatrixService matrices;
    private final RoutingProperties properties;
    private final TransactionTemplate readTransaction;
    private final Clock clock;

    @Autowired
    public TripEtaService(
            TripRepository trips,
            TripStopRepository stops,
            LoadRepository loads,
            DistanceMatrixService matrices,
            RoutingProperties properties,
            PlatformTransactionManager transactionManager) {
        this(trips, stops, loads, matrices, properties, transactionManager, Clock.systemUTC());
    }

    TripEtaService(
            TripRepository trips,
            TripStopRepository stops,
            LoadRepository loads,
            DistanceMatrixService matrices,
            RoutingProperties properties,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.trips = trips;
        this.stops = stops;
        this.loads = loads;
        this.matrices = matrices;
        this.properties = properties;
        TransactionTemplate template = transactionManager == null ? null : new TransactionTemplate(transactionManager);
        if (template != null) template.setReadOnly(true);
        this.readTransaction = template;
        this.clock = clock;
    }

    public TripEtaView tripEta(UUID tripId, Integer serviceMinutesPerStop) {
        int serviceMinutes = serviceMinutes(serviceMinutesPerStop);
        TripSnapshot snapshot = read(() -> snapshotOfTrip(tripId));
        return estimate(snapshot, serviceMinutes);
    }

    /** Never fails for a missing trip or routing: the reason is reported in the view instead. */
    public LoadEtaView loadEta(UUID loadId, Integer serviceMinutesPerStop) {
        int serviceMinutes = serviceMinutes(serviceMinutesPerStop);
        TripSnapshot snapshot = read(() -> {
            if (!loads.existsById(loadId)) {
                throw new ResourceNotFoundException("Load not found: " + loadId);
            }
            List<TripStop> loadStops = stops.findWithTripByLoadIdOrderByOrderAsc(loadId);
            Trip chosen = loadStops.stream()
                    .map(TripStop::getTrip)
                    .filter(trip -> !closed(trip.getStatus()))
                    .findFirst()
                    .orElse(loadStops.isEmpty() ? null : loadStops.getLast().getTrip());
            return chosen == null ? null : snapshotOfTrip(chosen.getId());
        });
        OffsetDateTime now = now();
        if (snapshot == null) {
            return new LoadEtaView(
                    loadId, null, false, "LOAD_NOT_ON_TRIP", now, null, null, null, null, null, List.of());
        }
        TripEtaView eta;
        try {
            eta = estimate(snapshot, serviceMinutes);
        } catch (ApiException routingFailure) {
            if (!routingFailure.getStatus().is5xxServerError()) throw routingFailure;
            return new LoadEtaView(
                    loadId,
                    snapshot.tripId(),
                    false,
                    routingFailure.getCode(),
                    now,
                    null,
                    null,
                    null,
                    null,
                    null,
                    List.of());
        }
        StopEta pickup = eta.stops().stream()
                .filter(s -> loadId.equals(s.loadId()) && "PICKUP".equalsIgnoreCase(s.type()))
                .findFirst()
                .orElse(null);
        StopEta delivery = eta.stops().stream()
                .filter(s -> loadId.equals(s.loadId()) && "DELIVERY".equalsIgnoreCase(s.type()))
                .reduce((first, second) -> second)
                .orElse(null);
        return new LoadEtaView(
                loadId,
                eta.tripId(),
                true,
                null,
                eta.computedAt(),
                pickup == null ? null : pickup.eta(),
                pickup == null ? null : pickup.etaSource(),
                delivery == null ? null : delivery.eta(),
                delivery == null ? null : delivery.etaSource(),
                delivery == null ? null : delivery.lateMinutes(),
                eta.limitations());
    }

    TripEtaView estimate(TripSnapshot trip, int serviceMinutes) {
        OffsetDateTime computedAt = now();
        long serviceSeconds = serviceMinutes * 60L;
        List<String> limitations = new ArrayList<>();
        List<StopSnapshot> all = trip.stops();
        List<StopEta> result = new ArrayList<>(all.size());

        int firstPending = 0;
        while (firstPending < all.size() && !all.get(firstPending).pending()) firstPending++;
        List<StopSnapshot> started = all.subList(0, firstPending);
        List<StopSnapshot> pending = all.subList(firstPending, all.size());
        if (pending.stream().anyMatch(stop -> !stop.pending())) {
            // The saved order has a started stop after a pending one: route only the pending ones, in order.
            limitations.add("STARTED_STOP_AFTER_PENDING");
            started = all.stream().filter(stop -> !stop.pending()).toList();
            pending = all.stream().filter(StopSnapshot::pending).toList();
        }
        for (StopSnapshot stop : started) {
            result.add(stopEta(stop, ACTUAL, stop.observedArrival(), null, null));
        }

        String startSource = null;
        String provider = null;
        if (!pending.isEmpty() && closed(trip.status())) {
            limitations.add("TRIP_CLOSED");
            for (StopSnapshot stop : pending) result.add(stopEta(stop, UNAVAILABLE, null, null, null));
        } else if (!pending.isEmpty()) {
            OffsetDateTime clockAt = computedAt;
            Coordinate start;
            if (!started.isEmpty()) {
                StopSnapshot last = started.getLast();
                start = last.coordinate();
                startSource = "LAST_STARTED_STOP";
                OffsetDateTime observed = last.lastObserved();
                if (observed != null && observed.isAfter(clockAt)) clockAt = observed;
                if (!"DEPARTED".equalsIgnoreCase(last.status())) clockAt = clockAt.plusSeconds(serviceSeconds);
            } else if (trip.truckLocation() != null) {
                start = trip.truckLocation();
                startSource = "TRUCK_LOCATION";
            } else {
                start = pending.getFirst().coordinate();
                startSource = "FIRST_PENDING_STOP";
                limitations.add("START_LOCATION_INFERRED");
            }
            if (start == null || pending.stream().anyMatch(stop -> stop.coordinate() == null)) {
                throw new ApiException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "ROUTE_PLAN_COORDINATE_INVALID",
                        "A stop of the trip has no valid coordinates");
            }
            List<Coordinate> points = new ArrayList<>();
            points.add(start);
            pending.forEach(stop -> points.add(stop.coordinate()));
            List<Leg> legs = legs(points);
            provider = matrices.providerName();

            boolean reachable = true;
            for (int i = 0; i < pending.size(); i++) {
                StopSnapshot stop = pending.get(i);
                Leg leg = legs.get(i);
                if (!reachable || leg == null) {
                    if (reachable) limitations.add("ROUTE_UNREACHABLE");
                    reachable = false;
                    result.add(stopEta(stop, UNAVAILABLE, null, null, null));
                    continue;
                }
                OffsetDateTime arrival = clockAt.plusSeconds(leg.durationSeconds());
                OffsetDateTime serviceStart = stop.windowStart() != null && arrival.isBefore(stop.windowStart())
                        ? stop.windowStart()
                        : arrival;
                clockAt = serviceStart.plusSeconds(serviceSeconds);
                result.add(stopEta(stop, ROUTED, arrival, leg.durationSeconds(), leg.distanceMeters()));
            }
        }
        if (serviceMinutes == 0 && result.stream().anyMatch(s -> ROUTED.equals(s.etaSource()))) {
            limitations.add("SERVICE_TIME_NOT_MODELLED");
        }
        return new TripEtaView(
                trip.tripId(),
                trip.status(),
                computedAt,
                provider,
                provider == null ? null : matrices.providerProfile(),
                startSource,
                serviceMinutes,
                List.copyOf(new LinkedHashSet<>(limitations)),
                result);
    }

    /** Consecutive legs, read from distance matrices no larger than the configured point bound. */
    private List<Leg> legs(List<Coordinate> points) {
        int window = Math.max(2, properties.maxMatrixPoints());
        List<Leg> legs = new ArrayList<>(points.size() - 1);
        for (int from = 0; from < points.size() - 1; from += window - 1) {
            List<Coordinate> chunk = points.subList(from, Math.min(points.size(), from + window));
            DistanceMatrix matrix;
            try {
                matrix = matrices.matrix(chunk);
            } catch (RoutingUnavailableException exception) {
                HttpStatus status = exception.getReason() == RoutingUnavailableException.Reason.NOT_CONFIGURED
                        ? HttpStatus.SERVICE_UNAVAILABLE
                        : HttpStatus.BAD_GATEWAY;
                throw new ApiException(status, exception.code(), exception.getMessage());
            }
            for (int i = 0; i < chunk.size() - 1; i++) {
                legs.add(
                        matrix.reachable(i, i + 1)
                                ? new Leg(matrix.durationSeconds(i, i + 1), matrix.distanceMeters(i, i + 1))
                                : null);
            }
        }
        return legs;
    }

    private static StopEta stopEta(
            StopSnapshot stop, String source, OffsetDateTime eta, Long travelSeconds, Double distanceMeters) {
        Long late = null;
        if (eta != null && stop.windowEnd() != null) {
            late = Math.max(0, Duration.between(stop.windowEnd(), eta).toMinutes());
        }
        return new StopEta(
                stop.id(),
                stop.loadId(),
                stop.type(),
                stop.order(),
                stop.status(),
                source,
                eta,
                stop.windowStart(),
                stop.windowEnd(),
                late,
                travelSeconds,
                distanceMeters);
    }

    private TripSnapshot snapshotOfTrip(UUID tripId) {
        Trip trip =
                trips.findById(tripId).orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + tripId));
        Truck truck = trip.getTruck();
        Coordinate truckLocation = truck == null
                ? null
                : coordinate(truck.getCurrentLocationLatitude(), truck.getCurrentLocationLongitude());
        List<StopSnapshot> snapshots = stops.findByTripIdOrderByOrderAsc(tripId).stream()
                .map(stop -> new StopSnapshot(
                        stop.getId(),
                        stop.getLoad() == null ? null : stop.getLoad().getId(),
                        stop.getType(),
                        stop.getOrder(),
                        stop.getStatus() == null ? "PENDING" : stop.getStatus(),
                        stop.getAppointmentStart(),
                        stop.getAppointmentEnd(),
                        coordinate(stop.getLocationLatitude(), stop.getLocationLongitude()),
                        stop.getArrivedAt(),
                        stop.getServiceStartedAt(),
                        stop.getServiceCompletedAt(),
                        stop.getDepartedAt()))
                .toList();
        return new TripSnapshot(trip.getId(), trip.getStatus(), truckLocation, snapshots);
    }

    private <T> T read(Supplier<T> work) {
        return readTransaction == null ? work.get() : readTransaction.execute(status -> work.get());
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    private static int serviceMinutes(Integer requested) {
        int value = requested == null ? 0 : requested;
        if (value < 0 || value > MAX_SERVICE_MINUTES) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "SERVICE_MINUTES_INVALID",
                    "serviceMinutesPerStop must be between 0 and " + MAX_SERVICE_MINUTES,
                    Map.of("max", MAX_SERVICE_MINUTES));
        }
        return value;
    }

    private static boolean closed(String status) {
        return status != null && CLOSED_TRIP_STATUSES.contains(status.toUpperCase(Locale.ROOT));
    }

    private static Coordinate coordinate(Double latitude, Double longitude) {
        if (latitude == null
                || longitude == null
                || !Coordinate.validLatitude(latitude)
                || !Coordinate.validLongitude(longitude)) {
            return null;
        }
        return new Coordinate(latitude, longitude);
    }

    record TripSnapshot(UUID tripId, String status, Coordinate truckLocation, List<StopSnapshot> stops) {}

    record StopSnapshot(
            UUID id,
            UUID loadId,
            String type,
            Integer order,
            String status,
            OffsetDateTime windowStart,
            OffsetDateTime windowEnd,
            Coordinate coordinate,
            OffsetDateTime arrivedAt,
            OffsetDateTime serviceStartedAt,
            OffsetDateTime serviceCompletedAt,
            OffsetDateTime departedAt) {

        boolean pending() {
            return "PENDING".equalsIgnoreCase(status);
        }

        OffsetDateTime observedArrival() {
            if (arrivedAt != null) return arrivedAt;
            if (serviceStartedAt != null) return serviceStartedAt;
            return lastObserved();
        }

        OffsetDateTime lastObserved() {
            OffsetDateTime latest = null;
            for (OffsetDateTime value :
                    new OffsetDateTime[] {arrivedAt, serviceStartedAt, serviceCompletedAt, departedAt}) {
                if (value != null && (latest == null || value.isAfter(latest))) latest = value;
            }
            return latest;
        }
    }

    private record Leg(long durationSeconds, double distanceMeters) {}
}
