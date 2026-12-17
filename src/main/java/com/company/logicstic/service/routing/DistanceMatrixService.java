package com.company.logicstic.service.routing;

import com.company.logicstic.integration.routing.DistanceMatrix;
import com.company.logicstic.integration.routing.RoadRoutingProvider;
import com.company.logicstic.integration.routing.RoadRoutingProvider.Coordinate;
import com.company.logicstic.integration.routing.RoutingProperties;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Single boundary for distance-matrix requests. Enforces the configured point bound before any
 * provider call so a route preview can never fan out into an unbounded matrix.
 */
@Service
@RequiredArgsConstructor
public class DistanceMatrixService {

    private final RoadRoutingProvider provider;
    private final RoutingProperties properties;

    public DistanceMatrix matrix(List<Coordinate> coordinates) {
        if (coordinates == null || coordinates.isEmpty()) {
            throw new IllegalArgumentException("at least one matrix coordinate is required");
        }
        if (coordinates.size() > properties.maxMatrixPoints()) {
            throw new IllegalArgumentException("matrix point bound exceeded");
        }
        return provider.table(List.copyOf(coordinates));
    }

    public String providerName() {
        return provider.name();
    }

    public String providerProfile() {
        return properties.profile();
    }
}
