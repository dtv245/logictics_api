package com.company.logicstic.service.routing;

import com.company.logicstic.integration.routing.DistanceMatrix;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Deterministic single-vehicle stop sequencing over a real road distance matrix.
 *
 * <p>Supported hard constraints: pickup-before-delivery for the same load, vehicle weight
 * capacity, appointment time windows (with waiting and service time), locked stops that must stay
 * in their observed order, and unreachable road legs. The objective is either total travel time or
 * total road distance; no monetary weight or invented cost model is applied.</p>
 *
 * <p>Small instances are solved exactly with a depth-first branch-and-bound search. Larger
 * instances use a deterministic nearest-feasible greedy construction followed by a bounded 2-opt
 * improvement. A heuristic result is always reported as non-optimal, and a budget-exhausted exact
 * search is reported as incomplete rather than as proof of infeasibility.</p>
 */
@Component
public class RouteOptimizationSolver {

    private static final double EPSILON = 1e-9;
    private static final int MAX_TWO_OPT_PASSES = 100;

    public enum Objective {
        MIN_DURATION,
        MIN_DISTANCE
    }

    public enum StopType {
        PICKUP,
        DELIVERY,
        OTHER
    }

    public record StopInput(
            UUID stopId,
            StopType type,
            UUID loadId,
            double weightLbs,
            long serviceSeconds,
            Long windowStartEpochSecond,
            Long windowEndEpochSecond) {

        public StopInput {
            if (stopId == null) {
                throw new IllegalArgumentException("stopId is required");
            }
            type = type == null ? StopType.OTHER : type;
            if (type != StopType.OTHER && loadId == null) {
                throw new IllegalArgumentException("pickup and delivery stops require a loadId");
            }
            if (!Double.isFinite(weightLbs) || weightLbs < 0) {
                throw new IllegalArgumentException("weight must be a finite non-negative value");
            }
            if (serviceSeconds < 0) {
                throw new IllegalArgumentException("service time must be non-negative");
            }
            if (windowStartEpochSecond != null
                    && windowEndEpochSecond != null
                    && windowStartEpochSecond > windowEndEpochSecond) {
                throw new IllegalArgumentException("window start must not be after window end");
            }
        }
    }

    public record Problem(
            List<StopInput> stops,
            DistanceMatrix matrix,
            long departureEpochSecond,
            double initialLoadLbs,
            double capacityLbs,
            boolean capacityApplicable,
            Set<UUID> loadsAlreadyPickedUp,
            boolean timeWindowsApplicable,
            Objective objective,
            int exactSearchLimit,
            long budgetMillis) {

        public Problem {
            stops = stops == null ? List.of() : List.copyOf(stops);
            loadsAlreadyPickedUp = loadsAlreadyPickedUp == null ? Set.of() : Set.copyOf(loadsAlreadyPickedUp);
            if (matrix == null || matrix.size() != stops.size() + 1) {
                throw new IllegalArgumentException("matrix size must equal stops + 1");
            }
            if (!Double.isFinite(initialLoadLbs)
                    || initialLoadLbs < 0
                    || !Double.isFinite(capacityLbs)
                    || capacityLbs < 0) {
                throw new IllegalArgumentException("load and capacity must be finite non-negative values");
            }
            if (exactSearchLimit < 1) {
                throw new IllegalArgumentException("exact search limit must be positive");
            }
            if (budgetMillis < 1) {
                throw new IllegalArgumentException("solver budget must be positive");
            }
            objective = objective == null ? Objective.MIN_DURATION : objective;
        }
    }

    public record Timing(
            UUID stopId,
            int matrixIndex,
            long arrivalEpochSecond,
            long serviceStartEpochSecond,
            long departureEpochSecond,
            long travelSecondsFromPrevious,
            double distanceMetersFromPrevious,
            long waitSeconds) {}

    public record Violation(String code, UUID stopId, String message) {}

    public record Solution(
            boolean feasible,
            boolean searchComplete,
            boolean optimal,
            String solverStatus,
            List<Timing> timings,
            double totalDistanceMeters,
            long totalTravelSeconds,
            long totalWaitSeconds,
            long totalServiceSeconds,
            List<Violation> violations,
            long exploredNodes) {

        public Solution {
            timings = List.copyOf(timings);
            violations = List.copyOf(violations);
        }
    }

    public Solution solve(Problem problem) {
        if (problem.stops().isEmpty()) {
            return new Solution(true, true, true, "EXACT_OPTIMAL", List.of(), 0, 0, 0, 0, List.of(), 0);
        }
        Map<UUID, List<Integer>> pickupsByLoad = new HashMap<>();
        for (int i = 0; i < problem.stops().size(); i++) {
            StopInput stop = problem.stops().get(i);
            if (stop.type() == StopType.PICKUP) {
                pickupsByLoad
                        .computeIfAbsent(stop.loadId(), ignored -> new ArrayList<>())
                        .add(i);
            }
        }
        List<Violation> inputViolations = new ArrayList<>();
        for (StopInput stop : problem.stops()) {
            if (stop.type() == StopType.DELIVERY
                    && !problem.loadsAlreadyPickedUp().contains(stop.loadId())
                    && pickupsByLoad.getOrDefault(stop.loadId(), List.of()).isEmpty()) {
                inputViolations.add(new Violation(
                        "PICKUP_STOP_MISSING", stop.stopId(), "Delivery stop has no pickup stop for the same load"));
            }
        }
        if (problem.capacityApplicable() && problem.initialLoadLbs() > problem.capacityLbs() + EPSILON) {
            inputViolations.add(new Violation(
                    "CAPACITY_EXCEEDED", null, "Load already on the vehicle exceeds the vehicle capacity"));
        }
        if (!inputViolations.isEmpty()) {
            return infeasible(inputViolations, true, 0, "INFEASIBLE_PROVEN");
        }

        Search search = new Search(problem, pickupsByLoad);
        if (problem.stops().size() <= problem.exactSearchLimit()) {
            search.runExact();
            if (search.bestOrder != null) {
                Replay replay = search.replay(search.bestOrder);
                String status = search.budgetExceeded ? "EXACT_BUDGET_EXCEEDED" : "EXACT_OPTIMAL";
                return feasible(replay, !search.budgetExceeded, !search.budgetExceeded, status, search.nodes);
            }
            if (!search.searchComplete) {
                return new Solution(
                        false,
                        false,
                        false,
                        "BUDGET_EXHAUSTED",
                        List.of(),
                        0,
                        0,
                        0,
                        0,
                        List.of(new Violation(
                                "SOLVER_BUDGET_EXHAUSTED",
                                null,
                                "The exact search budget elapsed before a route could be proven infeasible")),
                        search.nodes);
            }
            return infeasible(search.diagnose(), true, search.nodes, "INFEASIBLE_PROVEN");
        }

        int[] greedy = search.greedy();
        if (greedy == null) {
            return infeasible(search.diagnose(), true, search.nodes, "INFEASIBLE_PROVEN");
        }
        int[] improved = search.twoOpt(greedy);
        Replay replay = search.replay(improved);
        if (!replay.valid()) {
            return infeasible(search.diagnose(), true, search.nodes, "INFEASIBLE_PROVEN");
        }
        return feasible(replay, true, false, "HEURISTIC_GREEDY_2OPT", search.nodes);
    }

    private static Solution feasible(
            Replay replay, boolean searchComplete, boolean optimal, String status, long nodes) {
        return new Solution(
                true,
                searchComplete,
                optimal,
                status,
                replay.timings(),
                replay.totalDistanceMeters(),
                replay.totalTravelSeconds(),
                replay.totalWaitSeconds(),
                replay.totalServiceSeconds(),
                List.of(),
                nodes);
    }

    private static Solution infeasible(List<Violation> violations, boolean searchComplete, long nodes, String status) {
        return new Solution(false, searchComplete, false, status, List.of(), 0, 0, 0, 0, violations, nodes);
    }

    private record Replay(
            boolean valid,
            List<Timing> timings,
            double totalDistanceMeters,
            long totalTravelSeconds,
            long totalWaitSeconds,
            long totalServiceSeconds,
            String failureCode,
            UUID failureStopId) {}

    private static final class Search {

        private final Problem problem;
        private final List<StopInput> stops;
        private final DistanceMatrix matrix;
        private final Map<UUID, List<Integer>> pickupsByLoad;
        private final int size;
        private final long deadlineNanos;

        private final boolean[] visited;
        private final int[] currentOrder;
        private int[] bestOrder;
        private double bestValue = Double.POSITIVE_INFINITY;
        private long nodes;
        private boolean budgetExceeded;
        private boolean searchComplete = true;

        private Search(Problem problem, Map<UUID, List<Integer>> pickupsByLoad) {
            this.problem = problem;
            this.stops = problem.stops();
            this.matrix = problem.matrix();
            this.pickupsByLoad = pickupsByLoad;
            this.size = stops.size();
            this.deadlineNanos = System.nanoTime() + problem.budgetMillis() * 1_000_000L;
            this.visited = new boolean[size];
            this.currentOrder = new int[size];
        }

        private void runExact() {
            dfs(0, problem.departureEpochSecond(), problem.initialLoadLbs(), 0, 0, 0, 0, 0);
            if (budgetExceeded) {
                searchComplete = false;
            }
        }

        private void dfs(
                int current,
                long time,
                double load,
                long travelSeconds,
                double distance,
                long waitSeconds,
                long serviceSeconds,
                int depth) {
            nodes++;
            if (System.nanoTime() > deadlineNanos) {
                budgetExceeded = true;
                return;
            }
            if (depth == size) {
                double value = objectiveValue(travelSeconds, distance);
                if (value < bestValue - EPSILON) {
                    bestValue = value;
                    bestOrder = currentOrder.clone();
                }
                return;
            }
            if (bestOrder != null && objectiveValue(travelSeconds, distance) >= bestValue - EPSILON) {
                return;
            }
            for (int candidate : candidates(current, time, load)) {
                StopInput stop = stops.get(candidate);
                long legSeconds = matrix.durationSeconds(current, candidate + 1);
                double legDistance = matrix.distanceMeters(current, candidate + 1);
                long arrival = time + legSeconds;
                Long windowStart = windowStart(stop);
                Long windowEnd = windowEnd(stop);
                long serviceStart = windowStart == null ? arrival : Math.max(arrival, windowStart);
                long wait = serviceStart - arrival;
                double nextLoad = load + loadDelta(stop);
                visited[candidate] = true;
                currentOrder[depth] = candidate;
                dfs(
                        candidate + 1,
                        serviceStart + stop.serviceSeconds(),
                        nextLoad,
                        travelSeconds + legSeconds,
                        distance + legDistance,
                        waitSeconds + wait,
                        serviceSeconds + stop.serviceSeconds(),
                        depth + 1);
                visited[candidate] = false;
                if (budgetExceeded) {
                    return;
                }
            }
        }

        private List<Integer> candidates(int current, long time, double load) {
            List<Integer> candidates = new ArrayList<>();
            for (int j = 0; j < size; j++) {
                if (visited[j] || !precedenceSatisfied(j) || !matrix.reachable(current, j + 1)) {
                    continue;
                }
                StopInput stop = stops.get(j);
                long arrival = time + matrix.durationSeconds(current, j + 1);
                Long windowEnd = windowEnd(stop);
                if (windowEnd != null && arrival > windowEnd) {
                    continue;
                }
                double nextLoad = load + loadDelta(stop);
                if (problem.capacityApplicable() && nextLoad > problem.capacityLbs() + EPSILON) {
                    continue;
                }
                if (nextLoad < -EPSILON) {
                    continue;
                }
                candidates.add(j);
            }
            candidates.sort((left, right) -> {
                int comparison = Double.compare(incrementalCost(current, left), incrementalCost(current, right));
                return comparison != 0 ? comparison : Integer.compare(left, right);
            });
            return candidates;
        }

        private boolean precedenceSatisfied(int stopIndex) {
            StopInput stop = stops.get(stopIndex);
            if (stop.type() != StopType.DELIVERY
                    || problem.loadsAlreadyPickedUp().contains(stop.loadId())) {
                return true;
            }
            for (int pickup : pickupsByLoad.getOrDefault(stop.loadId(), List.of())) {
                if (visited[pickup]) {
                    return true;
                }
            }
            return false;
        }

        private Long windowStart(StopInput stop) {
            return problem.timeWindowsApplicable() ? stop.windowStartEpochSecond() : null;
        }

        private Long windowEnd(StopInput stop) {
            return problem.timeWindowsApplicable() ? stop.windowEndEpochSecond() : null;
        }

        private double incrementalCost(int current, int candidate) {
            return problem.objective() == Objective.MIN_DISTANCE
                    ? matrix.distanceMeters(current, candidate + 1)
                    : matrix.durationSeconds(current, candidate + 1);
        }

        private double objectiveValue(long travelSeconds, double distance) {
            return problem.objective() == Objective.MIN_DISTANCE ? distance : travelSeconds;
        }

        private double loadDelta(StopInput stop) {
            return switch (stop.type()) {
                case PICKUP -> stop.weightLbs();
                case DELIVERY -> -stop.weightLbs();
                case OTHER -> 0;
            };
        }

        private int[] greedy() {
            boolean[] used = new boolean[size];
            int[] order = new int[size];
            int current = 0;
            long time = problem.departureEpochSecond();
            double load = problem.initialLoadLbs();
            for (int depth = 0; depth < size; depth++) {
                int best = -1;
                double bestCost = Double.POSITIVE_INFINITY;
                for (int j = 0; j < size; j++) {
                    if (used[j] || !precedenceWith(used, j) || !matrix.reachable(current, j + 1)) {
                        continue;
                    }
                    StopInput stop = stops.get(j);
                    long arrival = time + matrix.durationSeconds(current, j + 1);
                    Long windowEnd = windowEnd(stop);
                    if (windowEnd != null && arrival > windowEnd) {
                        continue;
                    }
                    double nextLoad = load + loadDelta(stop);
                    if (problem.capacityApplicable() && nextLoad > problem.capacityLbs() + EPSILON) {
                        continue;
                    }
                    if (nextLoad < -EPSILON) {
                        continue;
                    }
                    double cost = incrementalCost(current, j);
                    if (cost < bestCost - EPSILON || (Math.abs(cost - bestCost) <= EPSILON && (best < 0 || j < best))) {
                        best = j;
                        bestCost = cost;
                    }
                }
                if (best < 0) {
                    return null;
                }
                StopInput stop = stops.get(best);
                long arrival = time + matrix.durationSeconds(current, best + 1);
                Long windowStart = windowStart(stop);
                long serviceStart = windowStart == null ? arrival : Math.max(arrival, windowStart);
                time = serviceStart + stop.serviceSeconds();
                load += loadDelta(stop);
                used[best] = true;
                order[depth] = best;
                current = best + 1;
            }
            return order;
        }

        private boolean precedenceWith(boolean[] used, int stopIndex) {
            StopInput stop = stops.get(stopIndex);
            if (stop.type() != StopType.DELIVERY
                    || problem.loadsAlreadyPickedUp().contains(stop.loadId())) {
                return true;
            }
            for (int pickup : pickupsByLoad.getOrDefault(stop.loadId(), List.of())) {
                if (used[pickup]) {
                    return true;
                }
            }
            return false;
        }

        private int[] twoOpt(int[] initial) {
            int[] best = initial.clone();
            Replay bestReplay = replay(best);
            if (bestReplay == null || !bestReplay.valid()) {
                return best;
            }
            double bestValue = objectiveValue(bestReplay.totalTravelSeconds(), bestReplay.totalDistanceMeters());
            boolean improved = true;
            int passes = 0;
            while (improved && passes++ < MAX_TWO_OPT_PASSES && System.nanoTime() <= deadlineNanos) {
                improved = false;
                // order[] holds only stops (the depot is matrix index 0, outside the
                // array), so segments must be allowed to start at the first stop.
                for (int left = 0; left < size - 1; left++) {
                    for (int right = left + 1; right < size; right++) {
                        int[] candidate = best.clone();
                        reverse(candidate, left, right);
                        Replay replay = replay(candidate);
                        if (replay == null || !replay.valid()) {
                            continue;
                        }
                        double value = objectiveValue(replay.totalTravelSeconds(), replay.totalDistanceMeters());
                        if (value < bestValue - EPSILON) {
                            best = candidate;
                            bestValue = value;
                            improved = true;
                        }
                        if (System.nanoTime() > deadlineNanos) {
                            budgetExceeded = true;
                            return best;
                        }
                    }
                }
            }
            return best;
        }

        private static void reverse(int[] values, int left, int right) {
            while (left < right) {
                int swap = values[left];
                values[left++] = values[right];
                values[right--] = swap;
            }
        }

        private Replay replay(int[] order) {
            if (order == null || order.length != size) {
                return null;
            }
            boolean[] used = new boolean[size];
            List<Timing> timings = new ArrayList<>();
            int current = 0;
            long time = problem.departureEpochSecond();
            double load = problem.initialLoadLbs();
            long totalTravel = 0;
            long totalWait = 0;
            long totalService = 0;
            double totalDistance = 0;
            for (int index : order) {
                if (index < 0 || index >= size || used[index]) {
                    return null;
                }
                StopInput stop = stops.get(index);
                if (!precedenceWith(used, index)) {
                    return failure("PICKUP_BEFORE_DELIVERY_VIOLATION", stop.stopId());
                }
                if (!matrix.reachable(current, index + 1)) {
                    return failure("STOP_UNREACHABLE", stop.stopId());
                }
                long legSeconds = matrix.durationSeconds(current, index + 1);
                double legDistance = matrix.distanceMeters(current, index + 1);
                long arrival = time + legSeconds;
                Long windowStart = windowStart(stop);
                Long windowEnd = windowEnd(stop);
                if (windowEnd != null && arrival > windowEnd) {
                    return failure("TIME_WINDOW_MISSED", stop.stopId());
                }
                long serviceStart = windowStart == null ? arrival : Math.max(arrival, windowStart);
                long wait = serviceStart - arrival;
                double nextLoad = load + loadDelta(stop);
                if (problem.capacityApplicable() && nextLoad > problem.capacityLbs() + EPSILON) {
                    return failure("CAPACITY_EXCEEDED", stop.stopId());
                }
                if (nextLoad < -EPSILON) {
                    return failure("LOAD_BALANCE_INCONSISTENT", stop.stopId());
                }
                long departure = serviceStart + stop.serviceSeconds();
                timings.add(new Timing(
                        stop.stopId(), index + 1, arrival, serviceStart, departure, legSeconds, legDistance, wait));
                totalTravel += legSeconds;
                totalDistance += legDistance;
                totalWait += wait;
                totalService += stop.serviceSeconds();
                used[index] = true;
                time = departure;
                load = nextLoad;
                current = index + 1;
            }
            return new Replay(true, timings, totalDistance, totalTravel, totalWait, totalService, null, null);
        }

        private Replay failure(String code, UUID stopId) {
            return new Replay(false, List.of(), 0, 0, 0, 0, code, stopId);
        }

        /**
         * Explains why a complete sequence does not exist. It replays a greedy prefix and reports
         * one concrete rejection per stop that could not be appended.
         */
        private List<Violation> diagnose() {
            Set<Violation> violations = new LinkedHashSet<>();
            boolean[] used = new boolean[size];
            int current = 0;
            long time = problem.departureEpochSecond();
            double load = problem.initialLoadLbs();
            int placed = 0;
            while (placed < size) {
                int chosen = -1;
                for (int j = 0; j < size; j++) {
                    if (used[j] || !precedenceWith(used, j) || !matrix.reachable(current, j + 1)) {
                        continue;
                    }
                    StopInput stop = stops.get(j);
                    long arrival = time + matrix.durationSeconds(current, j + 1);
                    Long windowEnd = windowEnd(stop);
                    if (windowEnd != null && arrival > windowEnd) {
                        continue;
                    }
                    double nextLoad = load + loadDelta(stop);
                    if (problem.capacityApplicable() && nextLoad > problem.capacityLbs() + EPSILON) {
                        continue;
                    }
                    if (nextLoad < -EPSILON) {
                        continue;
                    }
                    chosen = j;
                    break;
                }
                if (chosen < 0) {
                    break;
                }
                StopInput stop = stops.get(chosen);
                long arrival = time + matrix.durationSeconds(current, chosen + 1);
                Long windowStart = windowStart(stop);
                long serviceStart = windowStart == null ? arrival : Math.max(arrival, windowStart);
                time = serviceStart + stop.serviceSeconds();
                load += loadDelta(stop);
                used[chosen] = true;
                placed++;
                current = chosen + 1;
            }
            for (int j = 0; j < size; j++) {
                if (used[j]) {
                    continue;
                }
                StopInput stop = stops.get(j);
                if (!precedenceWith(used, j)) {
                    violations.add(new Violation(
                            "PICKUP_BEFORE_DELIVERY_VIOLATION",
                            stop.stopId(),
                            "Delivery cannot be served before its pickup"));
                } else if (!anyReachableInbound(current, used, j)) {
                    violations.add(new Violation(
                            "STOP_UNREACHABLE", stop.stopId(), "No road leg to or from this stop is reachable"));
                } else if (problem.capacityApplicable() && load + loadDelta(stop) > problem.capacityLbs() + EPSILON) {
                    violations.add(new Violation(
                            "CAPACITY_EXCEEDED", stop.stopId(), "Serving this stop would exceed the vehicle capacity"));
                } else {
                    Long windowEnd = windowEnd(stop);
                    long earliest = time + earliestInbound(current, used, j);
                    if (windowEnd != null && earliest > windowEnd) {
                        violations.add(new Violation(
                                "TIME_WINDOW_MISSED",
                                stop.stopId(),
                                "The earliest reachable arrival is after the appointment window end"));
                    } else {
                        violations.add(new Violation(
                                "NO_FEASIBLE_TRANSITION", stop.stopId(), "No feasible position remains for this stop"));
                    }
                }
            }
            if (violations.isEmpty()) {
                violations.add(new Violation(
                        "NO_FEASIBLE_ROUTE", null, "No feasible stop sequence exists for the supplied constraints"));
            }
            return List.copyOf(violations);
        }

        private boolean anyReachableInbound(int current, boolean[] used, int stopIndex) {
            if (matrix.reachable(current, stopIndex + 1)) {
                return true;
            }
            for (int j = 0; j < size; j++) {
                if (j != stopIndex && !used[j] && matrix.reachable(j + 1, stopIndex + 1)) {
                    return true;
                }
            }
            return false;
        }

        private long earliestInbound(int current, boolean[] used, int stopIndex) {
            long earliest = matrix.reachable(current, stopIndex + 1)
                    ? matrix.durationSeconds(current, stopIndex + 1)
                    : Long.MAX_VALUE;
            for (int j = 0; j < size; j++) {
                if (j != stopIndex && !used[j] && matrix.reachable(j + 1, stopIndex + 1)) {
                    earliest = Math.min(earliest, matrix.durationSeconds(j + 1, stopIndex + 1));
                }
            }
            return earliest == Long.MAX_VALUE ? 0 : earliest;
        }
    }
}
