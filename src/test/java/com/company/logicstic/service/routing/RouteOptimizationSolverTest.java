package com.company.logicstic.service.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.integration.routing.DistanceMatrix;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Objective;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Problem;
import com.company.logicstic.service.routing.RouteOptimizationSolver.Solution;
import com.company.logicstic.service.routing.RouteOptimizationSolver.StopInput;
import com.company.logicstic.service.routing.RouteOptimizationSolver.StopType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * All matrices in this class are synthetic fixtures. Durations are invented seconds and distances
 * are derived from them (or set explicitly); none of these values is road or traffic evidence.
 */
class RouteOptimizationSolverTest {

    private static final long T0 = 1_700_000_000L;
    private static final long NONE = DistanceMatrix.UNREACHABLE_DURATION;

    private final RouteOptimizationSolver solver = new RouteOptimizationSolver();

    @Test
    void findsTheShortestFeasibleOrderInsteadOfKeepingInputOrder() {
        List<StopInput> stops = List.of(other("A", 0), other("B", 0), other("C", 0));
        DistanceMatrix matrix = durations(new long[][] {
            {0, 100, 100, 100},
            {100, 0, 100, 1_000},
            {100, 100, 0, 100},
            {100, 1_000, 100, 0}
        });

        Solution solution = solver.solve(problem(stops, matrix, Objective.MIN_DURATION));

        assertTrue(solution.feasible());
        assertEquals(
                List.of(stopId("A"), stopId("B"), stopId("C")),
                solution.timings().stream().map(t -> t.stopId()).toList());
        assertEquals(300, solution.totalTravelSeconds());
    }

    @Test
    void deliveryCannotPrecedeItsPickupEvenWhenTheDeliveryIsCloser() {
        UUID load = UUID.randomUUID();
        List<StopInput> stops = List.of(
                new StopInput(stopId("D"), StopType.DELIVERY, load, 10, 0, null, null),
                new StopInput(stopId("P"), StopType.PICKUP, load, 10, 0, null, null));
        DistanceMatrix matrix = durations(new long[][] {
            {0, 10, 1_000},
            {10, 0, 10},
            {10, 10, 0}
        });

        Solution solution = solver.solve(problem(stops, matrix, Objective.MIN_DURATION));

        assertTrue(solution.feasible());
        assertEquals(
                List.of(stopId("P"), stopId("D")),
                solution.timings().stream().map(t -> t.stopId()).toList());
        assertEquals(1_010, solution.totalTravelSeconds());
    }

    @Test
    void capacityForcesADeliveryBeforeTheSecondPickup() {
        UUID loadA = UUID.randomUUID();
        UUID loadB = UUID.randomUUID();
        List<StopInput> stops = List.of(
                new StopInput(stopId("PA"), StopType.PICKUP, loadA, 60, 0, null, null),
                new StopInput(stopId("DA"), StopType.DELIVERY, loadA, 60, 0, null, null),
                new StopInput(stopId("PB"), StopType.PICKUP, loadB, 60, 0, null, null));
        DistanceMatrix matrix = durations(new long[][] {
            {0, 10, 10, 10},
            {10, 0, 100, 10},
            {10, 10, 0, 100},
            {10, 10, 10, 0}
        });
        Problem problem =
                new Problem(stops, matrix, T0, 0, 100, true, Set.of(), true, Objective.MIN_DURATION, 8, 2_000);

        Solution solution = solver.solve(problem);

        assertTrue(solution.feasible());
        assertEquals(
                List.of(stopId("PA"), stopId("DA"), stopId("PB")),
                solution.timings().stream().map(t -> t.stopId()).toList());
        assertEquals(210, solution.totalTravelSeconds());
    }

    @Test
    void missedAppointmentWindowIsReportedAsInfeasibleWithAReason() {
        StopInput stop = new StopInput(stopId("A"), StopType.OTHER, null, 0, 0, null, T0 + 50);
        DistanceMatrix matrix = durations(new long[][] {{0, 100}, {100, 0}});

        Solution solution = solver.solve(problem(List.of(stop), matrix, Objective.MIN_DURATION));

        assertFalse(solution.feasible());
        assertTrue(solution.searchComplete());
        assertTrue(solution.violations().stream()
                .anyMatch(v ->
                        "TIME_WINDOW_MISSED".equals(v.code()) && stopId("A").equals(v.stopId())));
    }

    @Test
    void waitsForTheWindowAndIncludesServiceTime() {
        StopInput stop = new StopInput(stopId("A"), StopType.OTHER, null, 0, 300, T0 + 500, T0 + 1_000);
        DistanceMatrix matrix = durations(new long[][] {{0, 100}, {100, 0}});

        Solution solution = solver.solve(problem(List.of(stop), matrix, Objective.MIN_DURATION));

        assertTrue(solution.feasible());
        assertEquals(100, solution.timings().get(0).travelSecondsFromPrevious());
        assertEquals(400, solution.timings().get(0).waitSeconds());
        assertEquals(T0 + 500, solution.timings().get(0).serviceStartEpochSecond());
        assertEquals(T0 + 800, solution.timings().get(0).departureEpochSecond());
        assertEquals(400, solution.totalWaitSeconds());
        assertEquals(300, solution.totalServiceSeconds());
    }

    @Test
    void unreachableStopIsReportedInsteadOfUsingStraightLineDistance() {
        StopInput stop = new StopInput(stopId("A"), StopType.OTHER, null, 0, 0, null, null);
        DistanceMatrix matrix = durations(new long[][] {
            {0, NONE},
            {NONE, 0}
        });

        Solution solution = solver.solve(problem(List.of(stop), matrix, Objective.MIN_DURATION));

        assertFalse(solution.feasible());
        assertEquals("STOP_UNREACHABLE", solution.violations().get(0).code());
    }

    @Test
    void distanceObjectiveCanChooseADifferentOrderThanDurationObjective() {
        List<StopInput> stops = List.of(other("A", 0), other("B", 0));
        DistanceMatrix matrix = new DistanceMatrix(
                new double[][] {
                    {0, 1_000, 9_000},
                    {1_000, 0, 1_000},
                    {9_000, 1_000, 0}
                },
                new long[][] {
                    {0, 100, 10},
                    {100, 0, 10},
                    {10, 10, 0}
                });

        Solution fastest = solver.solve(problem(stops, matrix, Objective.MIN_DURATION));
        Solution shortest = solver.solve(problem(stops, matrix, Objective.MIN_DISTANCE));

        assertEquals(
                List.of(stopId("B"), stopId("A")),
                fastest.timings().stream().map(t -> t.stopId()).toList());
        assertEquals(
                List.of(stopId("A"), stopId("B")),
                shortest.timings().stream().map(t -> t.stopId()).toList());
        assertEquals(2_000, shortest.totalDistanceMeters(), 0.0001);
    }

    @Test
    void largerInstancesUseTheBoundedHeuristicAndSaySo() {
        List<StopInput> stops = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            stops.add(other("S" + i, 0));
        }
        long[][] durations = new long[10][10];
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 10; j++) {
                durations[i][j] = Math.abs(i - j) * 10L;
            }
        }
        Problem problem = new Problem(
                stops, durations(durations), T0, 0, 0, false, Set.of(), true, Objective.MIN_DURATION, 8, 2_000);

        Solution solution = solver.solve(problem);

        assertTrue(solution.feasible());
        assertFalse(solution.optimal());
        assertEquals("HEURISTIC_GREEDY_2OPT", solution.solverStatus());
        assertEquals(9, solution.timings().size());
        assertEquals(90, solution.totalTravelSeconds());
    }

    @Test
    void bug08_twoOptCanChangeTheFirstStop() {
        // Greedy takes A first (closest to the depot): 10 + 100 = 110 s.
        // The optimum B -> A (11 + 1 = 12 s) needs a 2-opt move that starts at order[0].
        List<StopInput> stops = List.of(other("A", 0), other("B", 0));
        long[][] durations = {
            {0, 10, 11},
            {10, 0, 100},
            {11, 1, 0}
        };
        Problem problem = new Problem(
                stops, durations(durations), T0, 0, 0, false, Set.of(), true, Objective.MIN_DURATION, 1, 2_000);

        Solution solution = solver.solve(problem);

        assertEquals("HEURISTIC_GREEDY_2OPT", solution.solverStatus());
        assertEquals(12, solution.totalTravelSeconds());
        assertEquals(stopId("B"), solution.timings().getFirst().stopId());
    }

    @Test
    void exhaustedExactBudgetIsNotReportedAsProofOfInfeasibility() {
        List<StopInput> stops = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            stops.add(other("B" + i, 0));
        }
        long[][] durations = new long[13][13];
        for (int i = 0; i < 13; i++) {
            for (int j = 0; j < 13; j++) {
                durations[i][j] = i == j ? 0 : 100L + ((i * 37L + j * 17L) % 41L);
            }
        }
        Problem problem = new Problem(
                stops, durations(durations), T0, 0, 0, false, Set.of(), true, Objective.MIN_DURATION, 12, 5);

        Solution solution = solver.solve(problem);

        assertFalse(solution.searchComplete());
        assertTrue(Set.of("BUDGET_EXHAUSTED", "EXACT_BUDGET_EXCEEDED").contains(solution.solverStatus()));
    }

    @Test
    void deliveryWithoutAnyPickupIsRejectedBeforeSearch() {
        List<StopInput> stops =
                List.of(new StopInput(stopId("D"), StopType.DELIVERY, UUID.randomUUID(), 10, 0, null, null));
        DistanceMatrix matrix = durations(new long[][] {{0, 10}, {10, 0}});

        Solution solution = solver.solve(problem(stops, matrix, Objective.MIN_DURATION));

        assertFalse(solution.feasible());
        assertEquals("PICKUP_STOP_MISSING", solution.violations().get(0).code());
    }

    @Test
    void emptyProblemIsFeasibleAndDoesNoWork() {
        Solution solution = solver.solve(new Problem(
                List.of(),
                new DistanceMatrix(new double[][] {{0}}, new long[][] {{0}}),
                T0,
                0,
                0,
                false,
                Set.of(),
                true,
                Objective.MIN_DURATION,
                8,
                2_000));

        assertTrue(solution.feasible());
        assertTrue(solution.timings().isEmpty());
        assertNotNull(solution.solverStatus());
        assertEquals(0, solution.exploredNodes());
    }

    private static Problem problem(List<StopInput> stops, DistanceMatrix matrix, Objective objective) {
        return new Problem(stops, matrix, T0, 0, 0, false, Set.of(), true, objective, 8, 2_000);
    }

    private static StopInput other(String name, long serviceSeconds) {
        return new StopInput(stopId(name), StopType.OTHER, null, 0, serviceSeconds, null, null);
    }

    private static UUID stopId(String name) {
        return UUID.nameUUIDFromBytes(("stop-" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static DistanceMatrix durations(long[][] durations) {
        int size = durations.length;
        double[][] distances = new double[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                distances[i][j] =
                        durations[i][j] == DistanceMatrix.UNREACHABLE_DURATION ? Double.NaN : durations[i][j] * 10.0;
            }
        }
        return new DistanceMatrix(distances, durations);
    }
}
