package com.company.logicstic.integration.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Synthetic OSRM fixture. Every payload below is fabricated for the test; it is not measured road
 * data and must not be quoted as traffic evidence.
 */
class OsrmRoutingProviderTest {

    private HttpServer server;
    private volatile String routeBody;
    private volatile String tableBody;
    private volatile int responseStatus;
    private volatile long delayMillis;
    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @BeforeEach
    void startServer() throws IOException {
        responseStatus = 200;
        delayMillis = 0;
        routeBody = """
                {"code":"Ok","routes":[{"distance":1200.5,"duration":90.4}]}
                """;
        tableBody = """
                {"code":"Ok",
                 "distances":[[0,100,300],[120,0,200],[130,210,0]],
                 "durations":[[0,10,30],[20,0,20],[31,21,0]]}
                """;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
            String path = exchange.getRequestURI().getPath();
            String body = path.startsWith("/route/v1/") ? routeBody : tableBody;
            int status = responseStatus;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void routeParsesDistanceAndCeilsDuration() {
        OsrmRoutingProvider provider = provider(Duration.ofSeconds(2));
        RoadRoutingProvider.RouteLeg leg = provider.route(
                new RoadRoutingProvider.Coordinate(10.0, 106.0), new RoadRoutingProvider.Coordinate(10.1, 106.1));
        assertEquals(1200.5, leg.distanceMeters(), 0.0001);
        assertEquals(91, leg.durationSeconds());
    }

    @Test
    void tablePreservesAsymmetryAndMarksNullCellsUnreachable() {
        tableBody = """
                {"code":"Ok",
                 "distances":[[0,100,null],[120,0,200],[130,210,0]],
                 "durations":[[0,10,null],[20,0,20],[31,21,0]]}
                """;
        OsrmRoutingProvider provider = provider(Duration.ofSeconds(2));
        DistanceMatrix matrix = provider.table(List.of(
                new RoadRoutingProvider.Coordinate(10.0, 106.0),
                new RoadRoutingProvider.Coordinate(10.1, 106.1),
                new RoadRoutingProvider.Coordinate(10.2, 106.2)));

        assertEquals(3, matrix.size());
        assertEquals(100, matrix.distanceMeters(0, 1), 0.0001);
        assertEquals(120, matrix.distanceMeters(1, 0), 0.0001);
        assertEquals(10, matrix.durationSeconds(0, 1));
        assertEquals(20, matrix.durationSeconds(1, 0));
        assertFalse(matrix.reachable(0, 2));
        assertTrue(matrix.reachable(2, 0));
        assertTrue(Double.isNaN(matrix.distanceMeters(0, 2)));
    }

    @Test
    void rejectedProviderCodeIsReportedAsRejected() {
        routeBody = """
                {"code":"NoRoute","routes":[]}
                """;
        OsrmRoutingProvider provider = provider(Duration.ofSeconds(2));
        RoutingUnavailableException exception = assertThrows(
                RoutingUnavailableException.class,
                () -> provider.route(
                        new RoadRoutingProvider.Coordinate(1, 1), new RoadRoutingProvider.Coordinate(2, 2)));
        assertEquals(RoutingUnavailableException.Reason.REJECTED, exception.getReason());
        assertEquals("ROUTE_PROVIDER_REJECTED", exception.code());
    }

    @Test
    void malformedTableIsReportedAsInvalidResponse() {
        tableBody = """
                {"code":"Ok","distances":[[0,100],[120,0]]}
                """;
        OsrmRoutingProvider provider = provider(Duration.ofSeconds(2));
        RoutingUnavailableException exception = assertThrows(
                RoutingUnavailableException.class,
                () -> provider.table(
                        List.of(new RoadRoutingProvider.Coordinate(1, 1), new RoadRoutingProvider.Coordinate(2, 2))));
        assertEquals(RoutingUnavailableException.Reason.INVALID_RESPONSE, exception.getReason());
    }

    @Test
    void httpFailureIsReportedAsUnavailableWithoutLeakingTheUrl() {
        responseStatus = 500;
        OsrmRoutingProvider provider = provider(Duration.ofSeconds(2));
        RoutingUnavailableException exception = assertThrows(
                RoutingUnavailableException.class,
                () -> provider.route(
                        new RoadRoutingProvider.Coordinate(1, 1), new RoadRoutingProvider.Coordinate(2, 2)));
        assertEquals(RoutingUnavailableException.Reason.UNAVAILABLE, exception.getReason());
        assertFalse(exception.getMessage().contains("127.0.0.1"));
        assertFalse(exception.getMessage().contains("localhost"));
    }

    @Test
    void readTimeoutIsReportedAsUnavailable() {
        delayMillis = 400;
        OsrmRoutingProvider provider = provider(Duration.ofMillis(100));
        RoutingUnavailableException exception = assertThrows(
                RoutingUnavailableException.class,
                () -> provider.route(
                        new RoadRoutingProvider.Coordinate(1, 1), new RoadRoutingProvider.Coordinate(2, 2)));
        assertEquals(RoutingUnavailableException.Reason.UNAVAILABLE, exception.getReason());
    }

    @Test
    void unconfiguredProviderFailsExplicitlyInsteadOfInventingDistances() {
        OsrmRoutingProvider provider = new OsrmRoutingProvider(properties("", Duration.ofSeconds(1)), objectMapper);
        RoutingUnavailableException exception = assertThrows(
                RoutingUnavailableException.class,
                () -> provider.table(List.of(new RoadRoutingProvider.Coordinate(1, 1))));
        assertEquals(RoutingUnavailableException.Reason.NOT_CONFIGURED, exception.getReason());
        assertEquals("ROUTE_PROVIDER_NOT_CONFIGURED", exception.code());
    }

    @Test
    void coordinateRangeIsValidatedBeforeARequestIsBuilt() {
        assertThrows(IllegalArgumentException.class, () -> new RoadRoutingProvider.Coordinate(90.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new RoadRoutingProvider.Coordinate(0, 180.5));
        assertThrows(IllegalArgumentException.class, () -> new RoadRoutingProvider.Coordinate(Double.NaN, 0));
    }

    @Test
    void baseUrlMustBeAnAbsoluteHttpUrlWithoutQuery() {
        assertThrows(
                IllegalStateException.class,
                () -> new OsrmRoutingProvider(
                        properties("ftp://routing.example.test", Duration.ofSeconds(1)), objectMapper));
        assertThrows(
                IllegalStateException.class,
                () -> new OsrmRoutingProvider(properties("routing.example.test", Duration.ofSeconds(1)), objectMapper));
        assertThrows(
                IllegalStateException.class,
                () -> new OsrmRoutingProvider(
                        properties("https://routing.example.test?token=secret", Duration.ofSeconds(1)), objectMapper));
    }

    @Test
    void requestPathUsesLonLatOrderAndTheConfiguredProfile() {
        AtomicInteger requestCount = new AtomicInteger();
        server.createContext("/route/v1/driving/106.000000,10.000000;106.100000,10.100000", exchange -> {
            requestCount.incrementAndGet();
            String query = exchange.getRequestURI().getQuery();
            String body = "overview=false&steps=false".equals(query) ? """
                    {"code":"Ok","routes":[{"distance":1,"duration":1}]}
                    """ : """
                    {"code":"InvalidUrl","routes":[]}
                    """;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        OsrmRoutingProvider provider = provider(Duration.ofSeconds(2));
        provider.route(
                new RoadRoutingProvider.Coordinate(10.0, 106.0), new RoadRoutingProvider.Coordinate(10.1, 106.1));
        assertEquals(1, requestCount.get());
    }

    private OsrmRoutingProvider provider(Duration timeout) {
        return new OsrmRoutingProvider(
                properties("http://127.0.0.1:" + server.getAddress().getPort(), timeout), objectMapper);
    }

    private static RoutingProperties properties(String baseUrl, Duration timeout) {
        return new RoutingProperties(baseUrl, "driving", timeout, 20, 25, 8, 2_000L);
    }
}
