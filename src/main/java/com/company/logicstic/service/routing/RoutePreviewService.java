package com.company.logicstic.service.routing;

import com.company.logicstic.dto.routing.RouteObjective;
import com.company.logicstic.dto.routing.RoutePreviewRequest;
import com.company.logicstic.dto.routing.RoutePreviewView;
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
import com.company.logicstic.service.routing.RouteOptimizationSolver.Violation;
import com.company.logicstic.service.routing.RoutePreviewAssembler.Outcome;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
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
        RoutePlan plan = plan(tripId, request);
        List<Violation> violations = violationsBeforeRouting(plan);
        if (!violations.isEmpty()) {
            return withoutRouting(plan, false, "INFEASIBLE_PROVEN", violations);
        }
        if (plan.pending().isEmpty()) {
            plan.limitations().add("NO_PENDING_STOPS");
            return withoutRouting(plan, true, "NO_PENDING_STOPS", List.of());
        }
        if (plan.pending().size() > properties.maxStops()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ROUTE_PLAN_TOO_MANY_STOPS",
                    "The trip exceeds the configured optimisable stop limit",
                    Map.of("stopCount", plan.pending().size(), "maxStops", properties.maxStops()));
        }
        return RoutePreviewAssembler.view(plan, route(plan));
    }

    private RoutePlan plan(UUID tripId, RoutePreviewRequest request) {
        if (tripId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TRIP_ID_REQUIRED", "A trip id is required");
        }
        Trip trip = trips.findById(tripId).orElseThrow(() -> new ResourceNotFoundException("Trip", "id", tripId));
        if (trip.getStatus() != null && IMMUTABLE_TRIP_STATUSES.contains(trip.getStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "TRIP_IMMUTABLE_STATUS", "A completed or cancelled trip cannot be re-planned");
        }
        List<TripStop> stops = tripStops.findByTripIdOrderByOrderAsc(tripId);
        if (stops.isEmpty()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "ROUTE_PLAN_NO_STOPS", "The trip has no stops to plan");
        }
        return RoutePlan.of(trip, stops, request, clock);
    }

    /** Rules that no route can satisfy, so the road provider is not asked. */
    private static List<Violation> violationsBeforeRouting(RoutePlan plan) {
        List<Violation> violations = new ArrayList<>();
        Set<UUID> pickedUp = pickupLoads(plan.stops());
        for (TripStop stop : plan.pending()) {
            UUID loadId = TripStops.loadId(stop);
            if (TripStops.isDelivery(stop) && loadId != null && !pickedUp.contains(loadId)) {
                violations.add(new Violation(
                        "PICKUP_STOP_MISSING", stop.getId(), "Delivery stop has no pickup stop for the same load"));
            }
        }
        boolean hazmat = plan.stops().stream()
                .map(TripStop::getLoad)
                .anyMatch(load -> load != null && Boolean.TRUE.equals(load.getIsHazmat()));
        Truck truck = plan.trip().getTruck();
        if (hazmat && truck == null) {
            plan.limitations().add("HAZMAT_PLACARD_NOT_VERIFIED");
        } else if (hazmat && !Boolean.TRUE.equals(truck.getIsHazmatPlacarded())) {
            violations.add(new Violation(
                    "HAZMAT_TRUCK_NOT_PLACARDED",
                    null,
                    "The trip carries hazardous material but the assigned truck is not placarded"));
        }
        return violations;
    }

    private RoutePreviewView withoutRouting(
            RoutePlan plan, boolean feasible, String solverStatus, List<Violation> violations) {
        Solution solution = new Solution(feasible, true, feasible, solverStatus, List.of(), 0, 0, 0, 0, violations, 0);
        return RoutePreviewAssembler.view(plan, new Outcome(solution, false, "NONE", properties.profile(), 0));
    }

    private Outcome route(RoutePlan plan) {
        boolean capacityApplicable = capacityApplicable(plan);
        double initialLoad = initialLoad(plan);
        boolean hasWindows = plan.pending().stream()
                .anyMatch(stop -> stop.getAppointmentStart() != null || stop.getAppointmentEnd() != null);
        if (hasWindows && !plan.respectWindows()) {
            plan.limitations().add("TIME_WINDOWS_IGNORED");
        }
        List<Coordinate> points = new ArrayList<>();
        points.add(plan.start());
        List<StopInput> stops = new ArrayList<>();
        for (TripStop stop : plan.pending()) {
            points.add(TripStops.coordinateOf(stop));
            stops.add(stopInput(plan, stop));
        }
        Problem problem = new Problem(
                stops,
                matrix(points),
                plan.planningStart().toEpochSecond(),
                initialLoad,
                capacityApplicable ? plan.capacityLbs() + plan.weightTolerance() : 0,
                capacityApplicable,
                pickupLoads(plan.locked()),
                plan.respectWindows(),
                plan.objective() == RouteObjective.MIN_DISTANCE ? Objective.MIN_DISTANCE : Objective.MIN_DURATION,
                properties.exactSearchLimit(),
                properties.solverBudgetMillis());
        return new Outcome(
                solver.solve(problem),
                capacityApplicable,
                matrices.providerName(),
                matrices.providerProfile(),
                points.size());
    }

    private static Set<UUID> pickupLoads(List<TripStop> stops) {
        return stops.stream()
                .filter(TripStops::isPickup)
                .map(TripStops::loadId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /** Capacity is checked only when the truck's capacity and the weight of every pickup are known. */
    private static boolean capacityApplicable(RoutePlan plan) {
        if (plan.capacityLbs() == null) {
            plan.limitations().add("CAPACITY_NOT_EVALUATED");
            return false;
        }
        if (plan.stops().stream().anyMatch(stop -> TripStops.isPickup(stop) && TripStops.weightLbs(stop) == null)) {
            plan.limitations().add("LOAD_WEIGHT_MISSING");
            return false;
        }
        return true;
    }

    /** The weight on the truck after the locked stops. */
    private static double initialLoad(RoutePlan plan) {
        double load = 0;
        for (TripStop stop : plan.locked()) {
            Double weight = TripStops.weightLbs(stop);
            double value = weight == null ? 0 : Math.max(0, weight);
            if (TripStops.isPickup(stop)) {
                load += value;
            } else if (TripStops.isDelivery(stop)) {
                load -= value;
            }
        }
        if (load < 0) {
            plan.limitations().add("LOCKED_LOAD_BALANCE_INCONSISTENT");
            return 0;
        }
        return load;
    }

    private static StopInput stopInput(RoutePlan plan, TripStop stop) {
        StopType type = TripStops.isPickup(stop)
                ? StopType.PICKUP
                : TripStops.isDelivery(stop) ? StopType.DELIVERY : StopType.OTHER;
        UUID loadId = TripStops.loadId(stop);
        if (type != StopType.OTHER && loadId == null) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ROUTE_PLAN_LOAD_MISSING",
                    "A pickup or delivery stop has no load reference",
                    Map.of("stopId", String.valueOf(stop.getId())));
        }
        Double weight = TripStops.weightLbs(stop);
        if (weight != null && (!Double.isFinite(weight) || weight < 0)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ROUTE_PLAN_LOAD_WEIGHT_INVALID",
                    "A stop load has a non-finite or negative weight",
                    Map.of("stopId", String.valueOf(stop.getId())));
        }
        return new StopInput(
                stop.getId(),
                type,
                loadId,
                weight == null ? 0 : weight,
                plan.serviceSeconds(),
                plan.respectWindows() ? TripStops.epochSecond(stop.getAppointmentStart()) : null,
                plan.respectWindows() ? TripStops.epochSecond(stop.getAppointmentEnd()) : null);
    }

    private DistanceMatrix matrix(List<Coordinate> points) {
        try {
            return matrices.matrix(points);
        } catch (RoutingUnavailableException exception) {
            HttpStatus status = exception.getReason() == RoutingUnavailableException.Reason.NOT_CONFIGURED
                    ? HttpStatus.SERVICE_UNAVAILABLE
                    : HttpStatus.BAD_GATEWAY;
            throw new ApiException(status, exception.code(), exception.getMessage());
        }
    }
}
