package com.company.logicstic.service.routing;

import com.company.logicstic.dto.routing.RouteObjective;
import com.company.logicstic.dto.routing.RoutePreviewRequest;
import com.company.logicstic.dto.routing.RoutePreviewView;
import com.company.logicstic.dto.routing.RoutePreviewView.StopPlan;
import com.company.logicstic.dto.routing.RoutePreviewView.Totals;
import com.company.logicstic.dto.routing.RoutePreviewView.ViolationView;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.routing.DistanceMatrix;
import com.company.logicstic.integration.routing.RoadRoutingProvider.Coordinate;
import com.company.logicstic.integration.routing.RoutingProperties;
import com.company.logicstic.integration.routing.RoutingUnavailableException;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Objective;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Problem;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Solution;
import com.company.logicstic.service.routing.RouteOptimizationSolver.StopInput;
import com.company.logicstic.service.routing.RouteOptimizationSolver.StopType;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Timing;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Violation;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only route preview application service.
 *
 * <p>It composes the existing Trip/TripStop model with a real OSRM distance matrix and the
 * single-vehicle solver. It never mutates a Trip, a TripStop or any other row: no repository save,
 * update or delete is called. Locked stops (anything that is not {@code PENDING}) keep their
 * observed order at the front of the proposal and their recorded timestamps.</p>
 */
@Service
@RequiredArgsConstructor
public class RoutePreviewService {

    private static final Set<String> IMMUTABLE_TRIP_STATUSES = Set.of("COMPLETED", "CANCELLED");

    private final TripRepository trips;
    private final TripStopRepository tripStops;
    private final DistanceMatrixService matrices;
    private final RouteOptimizationSolver solver;
    private final RoutingProperties properties;
    private final Clock clock;

    @Transactional(readOnly = true)
    public RoutePreviewView preview(UUID tripId, RoutePreviewRequest request) {
        if (tripId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TRIP_ID_REQUIRED", "A trip id is required");
        }
        Trip trip = trips.findById(tripId).orElseThrow(() -> new ResourceNotFoundException("Trip", "id", tripId));
        if (trip.getStatus() != null && IMMUTABLE_TRIP_STATUSES.contains(trip.getStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "TRIP_IMMUTABLE_STATUS", "A completed or cancelled trip cannot be re-planned");
        }
        List<TripStop> all = tripStops.findByTripIdOrderByOrderAsc(tripId);
        if (all.isEmpty()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "ROUTE_PLAN_NO_STOPS", "The trip has no stops to plan");
        }

        RouteObjective objective =
                request == null || request.objective() == null ? RouteObjective.MIN_DURATION : request.objective();
        boolean respectWindows =
                request == null || request.respectTimeWindows() == null || request.respectTimeWindows();
        int serviceSeconds =
                (request == null || request.serviceMinutesPerStop() == null ? 0 : request.serviceMinutesPerStop()) * 60;
        OffsetDateTime requestedStart = request != null && request.departureAt() != null
                ? request.departureAt().toInstant().atOffset(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS)
                : OffsetDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);

        List<TripStop> locked =
                all.stream().filter(RoutePreviewService::isLocked).toList();
        List<TripStop> pending = all.stream().filter(stop -> !isLocked(stop)).toList();
        List<String> limitations = new ArrayList<>();

        OffsetDateTime planningStart = requestedStart;
        if (!locked.isEmpty()) {
            OffsetDateTime lastObserved = lastObserved(locked.get(locked.size() - 1));
            if (lastObserved != null && lastObserved.isAfter(planningStart)) {
                planningStart = lastObserved.truncatedTo(ChronoUnit.SECONDS);
            }
        }

        String startSource;
        Coordinate start;
        if (!locked.isEmpty()) {
            start = coordinateOf(locked.get(locked.size() - 1));
            startSource = "LAST_LOCKED_STOP";
        } else if (hasUsableTruckLocation(trip.getTruck())) {
            Truck truck = trip.getTruck();
            start = new Coordinate(truck.getCurrentLocationLatitude(), truck.getCurrentLocationLongitude());
            startSource = "TRUCK_LOCATION";
        } else {
            start = coordinateOf(pending.get(0));
            startSource = "FIRST_PENDING_STOP";
            limitations.add("START_LOCATION_INFERRED");
        }

        Set<UUID> lockedPickupLoads = locked.stream()
                .filter(stop -> isType(stop, "PICKUP"))
                .map(RoutePreviewService::loadId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        Set<UUID> pendingPickupLoads = pending.stream()
                .filter(stop -> isType(stop, "PICKUP"))
                .map(RoutePreviewService::loadId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));

        List<ViolationView> hardViolations = new ArrayList<>();
        for (TripStop stop : pending) {
            if (isType(stop, "DELIVERY")) {
                UUID loadId = loadId(stop);
                if (loadId != null && !lockedPickupLoads.contains(loadId) && !pendingPickupLoads.contains(loadId)) {
                    hardViolations.add(new ViolationView(
                            "PICKUP_STOP_MISSING", stop.getId(), "Delivery stop has no pickup stop for the same load"));
                }
            }
        }
        boolean hazmatRequired = all.stream()
                .map(TripStop::getLoad)
                .anyMatch(load -> load != null && Boolean.TRUE.equals(load.getIsHazmat()));
        Truck truck = trip.getTruck();
        if (hazmatRequired) {
            if (truck == null) {
                limitations.add("HAZMAT_PLACARD_NOT_VERIFIED");
            } else if (!Boolean.TRUE.equals(truck.getIsHazmatPlacarded())) {
                hardViolations.add(new ViolationView(
                        "HAZMAT_TRUCK_NOT_PLACARDED",
                        null,
                        "The trip carries hazardous material but the assigned truck is not placarded"));
            }
        }

        if (!hardViolations.isEmpty()) {
            return build(
                    trip,
                    all,
                    locked,
                    pending,
                    planningStart,
                    startSource,
                    objective,
                    respectWindows,
                    serviceSeconds,
                    capacityOf(truck),
                    false,
                    limitations,
                    "NONE",
                    properties.profile(),
                    0,
                    null,
                    hardViolations,
                    false);
        }

        if (pending.isEmpty()) {
            limitations.add("NO_PENDING_STOPS");
            return build(
                    trip,
                    all,
                    locked,
                    pending,
                    planningStart,
                    startSource,
                    objective,
                    respectWindows,
                    serviceSeconds,
                    capacityOf(truck),
                    false,
                    limitations,
                    "NONE",
                    properties.profile(),
                    0,
                    null,
                    List.of(),
                    true);
        }

        if (pending.size() > properties.maxStops()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ROUTE_PLAN_TOO_MANY_STOPS",
                    "The trip exceeds the configured optimisable stop limit",
                    Map.of("stopCount", pending.size(), "maxStops", properties.maxStops()));
        }

        boolean capacityApplicable = truck != null && truck.getVehicleCapacity() != null;
        if (!capacityApplicable) {
            limitations.add("CAPACITY_NOT_EVALUATED");
        } else {
            for (TripStop stop : all) {
                if (isType(stop, "PICKUP") && weightOf(stop.getLoad()) == null) {
                    capacityApplicable = false;
                    limitations.add("LOAD_WEIGHT_MISSING");
                    break;
                }
            }
        }
        double initialLoad = initialLoad(locked, limitations);
        double capacity = capacityApplicable ? truck.getVehicleCapacity() : 0;

        boolean anyWindow = pending.stream()
                .anyMatch(stop -> stop.getAppointmentStart() != null || stop.getAppointmentEnd() != null);
        if (!respectWindows && anyWindow) {
            limitations.add("TIME_WINDOWS_IGNORED");
        }

        List<Coordinate> points = new ArrayList<>();
        points.add(start);
        List<StopInput> stopInputs = new ArrayList<>();
        for (TripStop stop : pending) {
            points.add(coordinateOf(stop));
            StopType type = stopType(stop);
            UUID pendingLoadId = loadId(stop);
            if (type != StopType.OTHER && pendingLoadId == null) {
                throw new ApiException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "ROUTE_PLAN_LOAD_MISSING",
                        "A pickup or delivery stop has no load reference",
                        Map.of("stopId", String.valueOf(stop.getId())));
            }
            Double rawWeight = weightOf(stop.getLoad());
            if (rawWeight != null && (!Double.isFinite(rawWeight) || rawWeight < 0)) {
                throw new ApiException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "ROUTE_PLAN_LOAD_WEIGHT_INVALID",
                        "A stop load has a non-finite or negative weight",
                        Map.of("stopId", String.valueOf(stop.getId())));
            }
            stopInputs.add(new StopInput(
                    stop.getId(),
                    type,
                    pendingLoadId,
                    rawWeight == null ? 0 : rawWeight,
                    serviceSeconds,
                    respectWindows ? epoch(stop.getAppointmentStart()) : null,
                    respectWindows ? epoch(stop.getAppointmentEnd()) : null));
        }

        final DistanceMatrix matrix;
        try {
            matrix = matrices.matrix(points);
        } catch (RoutingUnavailableException exception) {
            throw providerFailure(exception);
        }

        Problem problem = new Problem(
                stopInputs,
                matrix,
                planningStart.toEpochSecond(),
                initialLoad,
                capacity,
                capacityApplicable,
                lockedPickupLoads,
                respectWindows,
                objective == RouteObjective.MIN_DISTANCE ? Objective.MIN_DISTANCE : Objective.MIN_DURATION,
                properties.exactSearchLimit(),
                properties.solverBudgetMillis());
        Solution solution = solver.solve(problem);

        return build(
                trip,
                all,
                locked,
                pending,
                planningStart,
                startSource,
                objective,
                respectWindows,
                serviceSeconds,
                capacityOf(truck),
                capacityApplicable,
                limitations,
                matrices.providerName(),
                matrices.providerProfile(),
                points.size(),
                solution,
                List.of(),
                false);
    }

    private RoutePreviewView build(
            Trip trip,
            List<TripStop> all,
            List<TripStop> locked,
            List<TripStop> pending,
            OffsetDateTime planningStart,
            String startSource,
            RouteObjective objective,
            boolean respectWindows,
            int serviceSeconds,
            Double capacityLbs,
            boolean capacityEvaluated,
            List<String> limitations,
            String provider,
            String providerProfile,
            int matrixPoints,
            Solution solution,
            List<ViolationView> preViolations,
            boolean noPendingStops) {

        boolean feasible = noPendingStops || (solution != null && solution.feasible());
        boolean searchComplete =
                preViolations.isEmpty() ? (noPendingStops || solution != null && solution.searchComplete()) : true;
        boolean optimal = noPendingStops || solution != null && solution.optimal();
        String solverStatus = noPendingStops
                ? "NO_PENDING_STOPS"
                : solution != null
                        ? solution.solverStatus()
                        : preViolations.isEmpty() ? "NOT_REQUIRED" : "INFEASIBLE_PROVEN";
        String status = feasible ? "FEASIBLE" : searchComplete ? "INFEASIBLE" : "UNKNOWN";

        List<StopPlan> currentOrder = new ArrayList<>();
        for (TripStop stop : all) {
            currentOrder.add(new StopPlan(
                    stop.getId(),
                    stop.getType(),
                    loadId(stop),
                    stop.getStatus(),
                    stop.getOrder() == null ? 0 : stop.getOrder(),
                    null,
                    isLocked(stop),
                    null,
                    stop.getAppointmentStart(),
                    stop.getAppointmentEnd(),
                    null,
                    null));
        }

        List<StopPlan> proposedOrder = new ArrayList<>();
        int sequence = 0;
        for (TripStop stop : locked) {
            proposedOrder.add(new StopPlan(
                    stop.getId(),
                    stop.getType(),
                    loadId(stop),
                    stop.getStatus(),
                    stop.getOrder() == null ? 0 : stop.getOrder(),
                    ++sequence,
                    true,
                    observedEta(stop),
                    stop.getAppointmentStart(),
                    stop.getAppointmentEnd(),
                    null,
                    null));
        }
        if (solution != null && solution.feasible()) {
            Map<UUID, TripStop> byId = pending.stream().collect(Collectors.toMap(TripStop::getId, Function.identity()));
            for (Timing timing : solution.timings()) {
                TripStop stop = byId.get(timing.stopId());
                if (stop == null) {
                    continue;
                }
                proposedOrder.add(new StopPlan(
                        stop.getId(),
                        stop.getType(),
                        loadId(stop),
                        stop.getStatus(),
                        stop.getOrder() == null ? 0 : stop.getOrder(),
                        ++sequence,
                        false,
                        at(timing.arrivalEpochSecond()),
                        stop.getAppointmentStart(),
                        stop.getAppointmentEnd(),
                        timing.travelSecondsFromPrevious(),
                        timing.distanceMetersFromPrevious()));
            }
        }

        Totals totals = null;
        if (feasible && solution != null) {
            OffsetDateTime completion = solution.timings().isEmpty()
                    ? planningStart
                    : at(solution.timings().get(solution.timings().size() - 1).departureEpochSecond());
            totals = new Totals(
                    solution.totalDistanceMeters(),
                    solution.totalTravelSeconds(),
                    solution.totalWaitSeconds(),
                    solution.totalServiceSeconds(),
                    completion);
        } else if (feasible) {
            OffsetDateTime completion = locked.isEmpty()
                    ? planningStart
                    : at(
                            lastObserved(locked.get(locked.size() - 1)) == null
                                    ? planningStart.toEpochSecond()
                                    : lastObserved(locked.get(locked.size() - 1))
                                            .toEpochSecond());
            totals = new Totals(0, 0, 0, 0, completion);
        }

        List<ViolationView> violations = new ArrayList<>(preViolations);
        if (solution != null) {
            for (Violation violation : solution.violations()) {
                violations.add(new ViolationView(violation.code(), violation.stopId(), violation.message()));
            }
        }

        String fingerprint = fingerprint(
                trip, all, planningStart, objective, respectWindows, serviceSeconds, provider, providerProfile);

        return new RoutePreviewView(
                fingerprint,
                trip.getId(),
                trip.getVersion(),
                trip.getStatus(),
                status,
                feasible,
                optimal,
                searchComplete,
                solverStatus,
                objective.name(),
                provider,
                providerProfile,
                startSource,
                matrixPoints,
                planningStart,
                capacityLbs,
                capacityEvaluated,
                respectWindows,
                List.copyOf(new LinkedHashSet<>(limitations)),
                currentOrder,
                proposedOrder,
                totals,
                violations);
    }

    private static ApiException providerFailure(RoutingUnavailableException exception) {
        HttpStatus status = exception.getReason() == RoutingUnavailableException.Reason.NOT_CONFIGURED
                ? HttpStatus.SERVICE_UNAVAILABLE
                : HttpStatus.BAD_GATEWAY;
        return new ApiException(status, exception.code(), exception.getMessage());
    }

    private static Coordinate coordinateOf(TripStop stop) {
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

    private static boolean isLocked(TripStop stop) {
        return stop.getStatus() != null && !"PENDING".equalsIgnoreCase(stop.getStatus());
    }

    private static boolean isType(TripStop stop, String type) {
        return stop.getType() != null && type.equalsIgnoreCase(stop.getType());
    }

    private static StopType stopType(TripStop stop) {
        if (isType(stop, "PICKUP")) {
            return StopType.PICKUP;
        }
        if (isType(stop, "DELIVERY")) {
            return StopType.DELIVERY;
        }
        return StopType.OTHER;
    }

    private static UUID loadId(TripStop stop) {
        Load load = stop.getLoad();
        return load == null ? null : load.getId();
    }

    private static Double weightOf(Load load) {
        return load == null ? null : load.getWeightLbs();
    }

    private static Double capacityOf(Truck truck) {
        return truck == null
                ? null
                : truck.getVehicleCapacity() == null
                        ? null
                        : truck.getVehicleCapacity().doubleValue();
    }

    private static boolean hasUsableTruckLocation(Truck truck) {
        return truck != null
                && truck.getCurrentLocationLatitude() != null
                && truck.getCurrentLocationLongitude() != null
                && Coordinate.validLatitude(truck.getCurrentLocationLatitude())
                && Coordinate.validLongitude(truck.getCurrentLocationLongitude());
    }

    private static double initialLoad(List<TripStop> locked, List<String> limitations) {
        double load = 0;
        for (TripStop stop : locked) {
            Double weight = weightOf(stop.getLoad());
            double value = weight == null ? 0 : Math.max(0, weight);
            if (isType(stop, "PICKUP")) {
                load += value;
            } else if (isType(stop, "DELIVERY")) {
                load -= value;
            }
        }
        if (load < 0) {
            limitations.add("LOCKED_LOAD_BALANCE_INCONSISTENT");
            return 0;
        }
        return load;
    }

    private static OffsetDateTime lastObserved(TripStop stop) {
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

    private static OffsetDateTime observedEta(TripStop stop) {
        if (stop.getArrivedAt() != null) {
            return stop.getArrivedAt();
        }
        if (stop.getServiceStartedAt() != null) {
            return stop.getServiceStartedAt();
        }
        return lastObserved(stop);
    }

    private static Long epoch(OffsetDateTime value) {
        return value == null ? null : value.toEpochSecond();
    }

    private static OffsetDateTime at(long epochSecond) {
        return OffsetDateTime.ofInstant(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC);
    }

    private static String fingerprint(
            Trip trip,
            List<TripStop> stops,
            OffsetDateTime planningStart,
            RouteObjective objective,
            boolean respectWindows,
            int serviceSeconds,
            String provider,
            String providerProfile) {
        StringBuilder canonical = new StringBuilder()
                .append(trip.getId())
                .append('|')
                .append(trip.getVersion())
                .append('|')
                .append(trip.getStatus())
                .append('|')
                .append(planningStart.toEpochSecond())
                .append('|')
                .append(objective)
                .append('|')
                .append(respectWindows)
                .append('|')
                .append(serviceSeconds)
                .append('|')
                .append(provider)
                .append('|')
                .append(providerProfile);
        for (TripStop stop : stops) {
            canonical
                    .append('|')
                    .append(stop.getId())
                    .append(':')
                    .append(stop.getOrder())
                    .append(':')
                    .append(stop.getStatus())
                    .append(':')
                    .append(stop.getType())
                    .append(':')
                    .append(loadId(stop))
                    .append(':')
                    .append(stop.getLocationLatitude())
                    .append(':')
                    .append(stop.getLocationLongitude())
                    .append(':')
                    .append(epoch(stop.getAppointmentStart()))
                    .append(':')
                    .append(epoch(stop.getAppointmentEnd()));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }
}
