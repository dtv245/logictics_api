package com.company.logicstic.service.routing;

import com.company.logicstic.dto.routing.RoutePreviewView;
import com.company.logicstic.dto.routing.RoutePreviewView.StopPlan;
import com.company.logicstic.dto.routing.RoutePreviewView.Totals;
import com.company.logicstic.dto.routing.RoutePreviewView.ViolationView;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Solution;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Timing;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Turns a plan and its solution into the answer of the preview API. */
final class RoutePreviewAssembler {

    private RoutePreviewAssembler() {}

    /** A solution, and the road data and checks that stand behind it. */
    record Outcome(
            Solution solution, boolean capacityEvaluated, String provider, String providerProfile, int matrixPoints) {}

    static RoutePreviewView view(RoutePlan plan, Outcome outcome) {
        Solution solution = outcome.solution();
        String status = solution.feasible() ? "FEASIBLE" : solution.searchComplete() ? "INFEASIBLE" : "UNKNOWN";
        Trip trip = plan.trip();
        return new RoutePreviewView(
                fingerprint(plan, outcome),
                trip.getId(),
                trip.getVersion(),
                trip.getStatus(),
                status,
                solution.feasible(),
                solution.optimal(),
                solution.searchComplete(),
                solution.solverStatus(),
                plan.objective().name(),
                outcome.provider(),
                outcome.providerProfile(),
                plan.startSource(),
                outcome.matrixPoints(),
                plan.planningStart(),
                plan.capacityLbs(),
                outcome.capacityEvaluated(),
                plan.respectWindows(),
                List.copyOf(new LinkedHashSet<>(plan.limitations())),
                plan.stops().stream()
                        .map(stop -> stopPlan(stop, null, null, null, null))
                        .toList(),
                proposedOrder(plan, solution),
                solution.feasible() ? totals(plan, solution) : null,
                solution.violations().stream()
                        .map(violation -> new ViolationView(violation.code(), violation.stopId(), violation.message()))
                        .toList());
    }

    private static List<StopPlan> proposedOrder(RoutePlan plan, Solution solution) {
        List<StopPlan> proposed = new ArrayList<>();
        for (TripStop stop : plan.locked()) {
            proposed.add(stopPlan(stop, proposed.size() + 1, TripStops.observedArrival(stop), null, null));
        }
        Map<UUID, TripStop> pending =
                plan.pending().stream().collect(Collectors.toMap(TripStop::getId, Function.identity()));
        for (Timing timing : solution.timings()) {
            proposed.add(stopPlan(
                    pending.get(timing.stopId()),
                    proposed.size() + 1,
                    at(timing.arrivalEpochSecond()),
                    timing.travelSecondsFromPrevious(),
                    timing.distanceMetersFromPrevious()));
        }
        return proposed;
    }

    private static StopPlan stopPlan(
            TripStop stop, Integer sequence, OffsetDateTime eta, Long travelSeconds, Double distanceMeters) {
        return new StopPlan(
                stop.getId(),
                stop.getType(),
                TripStops.loadId(stop),
                stop.getStatus(),
                stop.getOrder() == null ? 0 : stop.getOrder(),
                sequence,
                TripStops.isLocked(stop),
                eta,
                stop.getAppointmentStart(),
                stop.getAppointmentEnd(),
                travelSeconds,
                distanceMeters);
    }

    private static Totals totals(RoutePlan plan, Solution solution) {
        long completion;
        if (!solution.timings().isEmpty()) {
            completion = solution.timings().getLast().departureEpochSecond();
        } else {
            OffsetDateTime observed = TripStops.lastObserved(plan.locked().getLast());
            completion = (observed == null ? plan.planningStart() : observed).toEpochSecond();
        }
        return new Totals(
                solution.totalDistanceMeters(),
                solution.totalTravelSeconds(),
                solution.totalWaitSeconds(),
                solution.totalServiceSeconds(),
                at(completion));
    }

    private static OffsetDateTime at(long epochSecond) {
        return OffsetDateTime.ofInstant(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC);
    }

    /** SHA-256 over everything that decides the answer; two previews with one fingerprint had equal inputs. */
    private static String fingerprint(RoutePlan plan, Outcome outcome) {
        Trip trip = plan.trip();
        List<Object> inputs = new ArrayList<>();
        inputs.add(trip.getId());
        inputs.add(trip.getVersion());
        inputs.add(trip.getStatus());
        inputs.add(plan.planningStart().toEpochSecond());
        inputs.add(plan.objective());
        inputs.add(plan.respectWindows());
        inputs.add(plan.serviceSeconds());
        inputs.add(outcome.provider());
        inputs.add(outcome.providerProfile());
        for (TripStop stop : plan.stops()) {
            inputs.add(joined(
                    ":",
                    stop.getId(),
                    stop.getOrder(),
                    stop.getStatus(),
                    stop.getType(),
                    TripStops.loadId(stop),
                    stop.getLocationLatitude(),
                    stop.getLocationLongitude(),
                    TripStops.epochSecond(stop.getAppointmentStart()),
                    TripStops.epochSecond(stop.getAppointmentEnd())));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(joined("|", inputs.toArray()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }

    private static String joined(String separator, Object... values) {
        return Arrays.stream(values).map(String::valueOf).collect(Collectors.joining(separator));
    }
}
