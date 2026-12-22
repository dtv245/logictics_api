package com.company.logicstic.integration.routing;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OSRM-compatible road routing adapter.
 *
 * <p>Uses the public {@code route} and {@code table} services. The profile is operator
 * configuration; a client can never supply a routing host, profile or query. Responses are
 * bounded in size and every failure is mapped to a provider error without logging the request
 * URL, coordinates or any credential.</p>
 */
@Component
public class OsrmRoutingProvider implements RoadRoutingProvider {

    private static final Logger log = LoggerFactory.getLogger(OsrmRoutingProvider.class);
    private static final int MAX_RESPONSE_CHARS = 1_000_000;

    private final RoutingProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String baseUrl;

    public OsrmRoutingProvider(RoutingProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.baseUrl = normalizeAndValidate(properties.baseUrl());
        if (properties.configured()) {
            var factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(properties.requestTimeout());
            factory.setReadTimeout(properties.requestTimeout());
            this.restClient = RestClient.builder().requestFactory(factory).build();
        } else {
            this.restClient = null;
        }
    }

    @Override
    public String name() {
        return "OSRM";
    }

    @Override
    public RouteLeg route(Coordinate origin, Coordinate destination) {
        requireConfigured();
        String url = baseUrl + "/route/v1/" + properties.profile() + "/"
                + coordinate(origin) + ";" + coordinate(destination)
                + "?overview=false&steps=false";
        JsonNode root = fetch(url);
        requireOk(root, "route");
        JsonNode routes = root.path("routes");
        if (!routes.isArray() || routes.isEmpty()) {
            throw invalidResponse();
        }
        JsonNode route = routes.get(0);
        JsonNode distance = route.path("distance");
        JsonNode duration = route.path("duration");
        if (!distance.isNumber()
                || !duration.isNumber()
                || !Double.isFinite(distance.asDouble())
                || distance.asDouble() < 0
                || !Double.isFinite(duration.asDouble())
                || duration.asDouble() < 0) {
            throw invalidResponse();
        }
        return new RouteLeg(distance.asDouble(), (long) Math.ceil(duration.asDouble()));
    }

    @Override
    public DistanceMatrix table(List<Coordinate> coordinates) {
        requireConfigured();
        if (coordinates == null || coordinates.isEmpty()) {
            throw new IllegalArgumentException("at least one coordinate is required");
        }
        if (coordinates.size() > properties.maxMatrixPoints()) {
            throw new IllegalArgumentException("matrix point bound exceeded");
        }
        StringJoiner joined = new StringJoiner(";");
        for (Coordinate coordinate : coordinates) {
            if (coordinate == null) {
                throw new IllegalArgumentException("coordinates must not contain null");
            }
            joined.add(coordinate(coordinate));
        }
        String url = baseUrl + "/table/v1/" + properties.profile() + "/" + joined + "?annotations=distance,duration";
        JsonNode root = fetch(url);
        requireOk(root, "table");
        JsonNode distanceRows = root.path("distances");
        JsonNode durationRows = root.path("durations");
        int size = coordinates.size();
        if (!distanceRows.isArray()
                || !durationRows.isArray()
                || distanceRows.size() != size
                || durationRows.size() != size) {
            throw invalidResponse();
        }
        double[][] distances = new double[size][size];
        long[][] durations = new long[size][size];
        for (int i = 0; i < size; i++) {
            JsonNode distanceRow = distanceRows.get(i);
            JsonNode durationRow = durationRows.get(i);
            if (!distanceRow.isArray()
                    || !durationRow.isArray()
                    || distanceRow.size() != size
                    || durationRow.size() != size) {
                throw invalidResponse();
            }
            for (int j = 0; j < size; j++) {
                JsonNode distance = distanceRow.get(j);
                JsonNode duration = durationRow.get(j);
                if (isUnreachable(duration)) {
                    distances[i][j] = Double.NaN;
                    durations[i][j] = DistanceMatrix.UNREACHABLE_DURATION;
                    continue;
                }
                if (!distance.isNumber()
                        || !duration.isNumber()
                        || !Double.isFinite(distance.asDouble())
                        || distance.asDouble() < 0
                        || !Double.isFinite(duration.asDouble())
                        || duration.asDouble() < 0) {
                    throw invalidResponse();
                }
                distances[i][j] = distance.asDouble();
                durations[i][j] = (long) Math.ceil(duration.asDouble());
            }
        }
        return new DistanceMatrix(distances, durations);
    }

    private static boolean isUnreachable(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode();
    }

    private void requireConfigured() {
        if (!properties.configured()) {
            throw new RoutingUnavailableException(
                    RoutingUnavailableException.Reason.NOT_CONFIGURED, "No road routing provider is configured");
        }
    }

    private JsonNode fetch(String url) {
        final String body;
        try {
            body = restClient.get().uri(URI.create(url)).retrieve().body(String.class);
        } catch (Exception exception) {
            log.warn("OSRM request failed type={}", exception.getClass().getSimpleName());
            throw new RoutingUnavailableException(
                    RoutingUnavailableException.Reason.UNAVAILABLE, "Road routing provider is unavailable");
        }
        if (body == null || body.isBlank() || body.length() > MAX_RESPONSE_CHARS) {
            throw invalidResponse();
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root == null || !root.isObject()) {
                throw invalidResponse();
            }
            return root;
        } catch (RoutingUnavailableException exception) {
            throw exception;
        } catch (Exception exception) {
            log.warn(
                    "OSRM response could not be parsed type={}",
                    exception.getClass().getSimpleName());
            throw invalidResponse();
        }
    }

    private static void requireOk(JsonNode root, String operation) {
        String code = root.path("code").asString("");
        if (!"Ok".equals(code)) {
            throw new RoutingUnavailableException(
                    RoutingUnavailableException.Reason.REJECTED,
                    "Road routing provider rejected the " + operation + " request");
        }
    }

    private static RoutingUnavailableException invalidResponse() {
        return new RoutingUnavailableException(
                RoutingUnavailableException.Reason.INVALID_RESPONSE,
                "Road routing provider returned an invalid response");
    }

    private static String coordinate(Coordinate coordinate) {
        return String.format(Locale.ROOT, "%.6f,%.6f", coordinate.longitude(), coordinate.latitude());
    }

    private static String normalizeAndValidate(String configuredBaseUrl) {
        if (configuredBaseUrl == null || configuredBaseUrl.isBlank()) {
            return "";
        }
        URI uri;
        try {
            uri = URI.create(configuredBaseUrl.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("app.routing.base-url is not a valid URI");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || uri.getHost() == null
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            throw new IllegalStateException(
                    "app.routing.base-url must be an absolute http(s) URL without query or fragment");
        }
        String normalized = configuredBaseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
