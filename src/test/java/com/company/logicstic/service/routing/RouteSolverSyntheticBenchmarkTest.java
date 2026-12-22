package com.company.logicstic.service.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Solver-only synthetic benchmark.
 *
 * <p>The matrices are generated deterministically from index arithmetic; they are not road
 * distances, traffic measurements or provider samples. The printed numbers describe this JVM
 * instance only and must not be reported as a production or network routing benchmark.</p>
 */
class RouteSolverSyntheticBenchmarkTest {

    private static final long T0 = 1_700_000_000L;

    @Test
    void measuresSmallMediumAndLargeSyntheticInstances() {
        for (int size : new int[] {5, 10, 15, 20}) {
            for (int warmup = 0; warmup < 5; warmup++) {
                solver().solve(problem(size));
            }
            long iterations = 10;
            long started = System.nanoTime();
            Solution last = null;
            for (int run = 0; run < iterations; run++) {
                last = solver().solve(problem(size));
            }
            long elapsedMicros = (System.nanoTime() - started) / iterations / 1_000L;
            assertTrue(last != null && last.feasible(), "synthetic instance must be feasible");
            assertEquals(size, last.timings().size());
            assertTrue(elapsedMicros < 500_000, "solver must stay inside its bounded budget");
            System.out.println("ROUTE_SOLVER_BENCHMARK size=" + size
                    + " averageMicros=" + elapsedMicros
                    + " status=" + last.solverStatus()
                    + " optimal=" + last.optimal()
                    + " fixture=SYNTHETIC_MATRIX");
        }
    }

    private static RouteOptimizationSolver solver() {
        return new RouteOptimizationSolver();
    }

    private static Problem problem(int size) {
        List<StopInput> stops = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            stops.add(new StopInput(
                    UUID.nameUUIDFromBytes(("bench-" + i).getBytes(StandardCharsets.UTF_8)),
                    StopType.OTHER,
                    null,
                    0,
                    0,
                    null,
                    null));
        }
        int points = size + 1;
        double[][] distances = new double[points][points];
        long[][] durations = new long[points][points];
        for (int i = 0; i < points; i++) {
            for (int j = 0; j < points; j++) {
                if (i == j) {
                    continue;
                }
                long duration = 60 + ((i * 53L + j * 29L) % 240L);
                durations[i][j] = duration;
                distances[i][j] = duration * 12.5;
            }
        }
        return new Problem(
                stops,
                new DistanceMatrix(distances, durations),
                T0,
                0,
                0,
                false,
                Set.of(),
                true,
                Objective.MIN_DURATION,
                8,
                2_000);
    }
}
