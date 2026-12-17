package com.company.logicstic.integration.routing;

import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration boundary for road routing and single-vehicle route planning.
 *
 * <p>The base URL is operator configuration only. It is never accepted from an API client, which
 * removes the request-driven SSRF surface from this module. An empty base URL is a supported
 * state: the application still starts, and route preview fails with an explicit
 * {@code ROUTE_PROVIDER_NOT_CONFIGURED} error instead of inventing distances.</p>
 *
 * <p>Limits are deliberate API work bounds. The solver never silently truncates a trip: a trip
 * with more optimisable stops than {@code maxStops} is rejected.</p>
 */
@ConfigurationProperties(prefix = "app.routing")
@Validated
public record RoutingProperties(
        String baseUrl,
        String profile,
        Duration requestTimeout,
        @Positive Integer maxStops,
        @Positive Integer maxMatrixPoints,
        @Positive Integer exactSearchLimit,
        @Positive Long solverBudgetMillis) {

    /** Upper bound a {@code long}-backed exact search and the OSRM table request stay safe at. */
    public static final int HARD_MAX_STOPS = 20;

    public RoutingProperties {
        baseUrl = baseUrl == null ? "" : baseUrl.trim();
        profile = profile == null || profile.isBlank() ? "driving" : profile.trim();
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(5) : requestTimeout;
        maxStops = maxStops == null ? 20 : maxStops;
        maxMatrixPoints = maxMatrixPoints == null ? 25 : maxMatrixPoints;
        exactSearchLimit = exactSearchLimit == null ? 8 : exactSearchLimit;
        solverBudgetMillis = solverBudgetMillis == null ? 2_000L : solverBudgetMillis;
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("app.routing.request-timeout must be positive");
        }
        if (!profile.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("app.routing.profile must match [A-Za-z0-9_-]{1,32}");
        }
        if (maxStops < 1 || maxStops > HARD_MAX_STOPS) {
            throw new IllegalArgumentException("app.routing.max-stops must be between 1 and " + HARD_MAX_STOPS);
        }
        if (maxMatrixPoints < maxStops + 1) {
            throw new IllegalArgumentException("app.routing.max-matrix-points must be at least max-stops + 1");
        }
        if (exactSearchLimit < 1 || exactSearchLimit > maxStops) {
            throw new IllegalArgumentException("app.routing.exact-search-limit must be between 1 and max-stops");
        }
        if (solverBudgetMillis < 1) {
            throw new IllegalArgumentException("app.routing.solver-budget-millis must be positive");
        }
    }

    public boolean configured() {
        return !baseUrl.isBlank();
    }
}
