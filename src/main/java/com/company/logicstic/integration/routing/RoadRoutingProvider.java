package com.company.logicstic.integration.routing;

import java.util.List;

/** Port for real road routing. Implementations must never accept a client-supplied routing URL. */
public interface RoadRoutingProvider {

    /** Human-readable provider name included in preview evidence. */
    String name();

    RouteLeg route(Coordinate origin, Coordinate destination);

    DistanceMatrix table(List<Coordinate> coordinates);

    /** WGS84 coordinate. Validation happens at construction so invalid data never reaches a provider. */
    record Coordinate(double latitude, double longitude) {

        public Coordinate {
            if (!validLatitude(latitude) || !validLongitude(longitude)) {
                throw new IllegalArgumentException("coordinate is outside the WGS84 range");
            }
        }

        public static boolean validLatitude(double value) {
            return Double.isFinite(value) && value >= -90.0 && value <= 90.0;
        }

        public static boolean validLongitude(double value) {
            return Double.isFinite(value) && value >= -180.0 && value <= 180.0;
        }
    }

    record RouteLeg(double distanceMeters, long durationSeconds) {

        public RouteLeg {
            if (!Double.isFinite(distanceMeters) || distanceMeters < 0 || durationSeconds < 0) {
                throw new IllegalArgumentException("route leg must be non-negative");
            }
        }
    }
}
