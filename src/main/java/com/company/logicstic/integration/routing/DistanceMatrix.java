package com.company.logicstic.integration.routing;

import java.util.Arrays;

/**
 * Immutable asymmetric road distance/duration matrix returned by a routing provider.
 *
 * <p>Index {@code 0} is the provided start point; stop {@code i} is matrix index {@code i + 1}.
 * An unreachable leg is represented by {@link #UNREACHABLE_DURATION} in the duration matrix and
 * {@link Double#NaN} in the distance matrix. It is never converted into an estimated distance.</p>
 */
public final class DistanceMatrix {

    public static final long UNREACHABLE_DURATION = -1L;

    private final int size;
    private final double[][] distances;
    private final long[][] durations;

    public DistanceMatrix(double[][] distances, long[][] durations) {
        if (distances == null || durations == null) {
            throw new IllegalArgumentException("distance and duration matrices are required");
        }
        if (distances.length != durations.length) {
            throw new IllegalArgumentException("distance and duration matrices must have the same size");
        }
        this.size = distances.length;
        this.distances = new double[size][size];
        this.durations = new long[size][size];
        for (int i = 0; i < size; i++) {
            if (distances[i] == null || durations[i] == null
                    || distances[i].length != size || durations[i].length != size) {
                throw new IllegalArgumentException("distance and duration matrices must be square and equally sized");
            }
            for (int j = 0; j < size; j++) {
                long duration = durations[i][j];
                double distance = distances[i][j];
                if (duration == UNREACHABLE_DURATION) {
                    this.distances[i][j] = Double.NaN;
                    this.durations[i][j] = UNREACHABLE_DURATION;
                    continue;
                }
                if (duration < 0 || !Double.isFinite(distance) || distance < 0) {
                    throw new IllegalArgumentException("matrix cells must be non-negative or marked unreachable");
                }
                this.distances[i][j] = distance;
                this.durations[i][j] = duration;
            }
        }
    }

    public int size() {
        return size;
    }

    public boolean reachable(int from, int to) {
        return from >= 0 && from < size && to >= 0 && to < size
                && durations[from][to] != UNREACHABLE_DURATION;
    }

    public double distanceMeters(int from, int to) {
        return distances[from][to];
    }

    public long durationSeconds(int from, int to) {
        return durations[from][to];
    }

    /** Defensive copy for diagnostics and tests; callers never receive the internal arrays. */
    public double[][] copyDistances() {
        return Arrays.stream(distances).map(double[]::clone).toArray(double[][]::new);
    }

    /** Defensive copy for diagnostics and tests; callers never receive the internal arrays. */
    public long[][] copyDurations() {
        return Arrays.stream(durations).map(long[]::clone).toArray(long[][]::new);
    }
}
