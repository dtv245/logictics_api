package com.company.logicstic.service.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.routing.DistanceMatrix;
import com.company.logicstic.integration.routing.RoadRoutingProvider.Coordinate;
import com.company.logicstic.integration.routing.RoutingProperties;
import com.company.logicstic.integration.routing.RoutingUnavailableException;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class TripEtaServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T08:00:00Z");

    private final TripRepository trips = mock(TripRepository.class);
    private final TripStopRepository stops = mock(TripStopRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final DistanceMatrixService matrices = mock(DistanceMatrixService.class);
    private final List<List<Coordinate>> matrixCalls = new ArrayList<>();
    private TripEtaService service;
    private Trip trip;
    private final List<TripStop> tripStops = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = service(25);
        trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setStatus("ACTIVE");
        when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
        when(stops.findByTripIdOrderByOrderAsc(trip.getId())).thenAnswer(call -> List.copyOf(tripStops));
        when(matrices.providerName()).thenReturn("OSRM");
        when(matrices.providerProfile()).thenReturn("driving");
        // Every leg takes one hour and 10 km, whatever the points.
        when(matrices.matrix(any())).thenAnswer(call -> {
            List<Coordinate> points = call.getArgument(0);
            matrixCalls.add(points);
            int n = points.size();
            double[][] distances = new double[n][n];
            long[][] durations = new long[n][n];
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) {
                    distances[i][j] = i == j ? 0 : 10_000;
                    durations[i][j] = i == j ? 0 : 3_600;
                }
            return new DistanceMatrix(distances, durations);
        });
    }

    private TripEtaService service(int maxMatrixPoints) {
        RoutingProperties properties = new RoutingProperties(
                "http://osrm", "driving", null, Math.min(20, maxMatrixPoints - 1), maxMatrixPoints, 2, null);
        return new TripEtaService(
                trips,
                stops,
                loads,
                matrices,
                properties,
                mock(PlatformTransactionManager.class),
                Clock.fixed(Instant.from(NOW), ZoneOffset.UTC));
    }

    @Test
    void startedStopsReportRecordedTimesAndPendingStopsAreRoutedFromTheLastStartedStop() {
        Load load = load();
        TripStop pickup = stop(load, "PICKUP", 1, "DEPARTED");
        pickup.setArrivedAt(NOW.minusHours(2));
        pickup.setDepartedAt(NOW.minusHours(1));
        TripStop delivery = stop(load, "DELIVERY", 2, "PENDING");
        delivery.setAppointmentEnd(NOW.plusMinutes(30));

        var eta = service.tripEta(trip.getId(), null);

        assertEquals("LAST_STARTED_STOP", eta.startSource());
        assertEquals(
                List.of("ACTUAL", "ROUTED"),
                eta.stops().stream().map(s -> s.etaSource()).toList());
        assertEquals(NOW.minusHours(2), eta.stops().get(0).eta());
        assertEquals(NOW.plusHours(1), eta.stops().get(1).eta());
        assertEquals(30L, eta.stops().get(1).lateMinutes());
        assertEquals(3600L, eta.stops().get(1).travelSecondsFromPrevious());
        assertTrue(eta.limitations().contains("SERVICE_TIME_NOT_MODELLED"));
        assertEquals("OSRM", eta.provider());
    }

    @Test
    void routingStartsAtTheTruckAndWaitsForAppointmentWindowsAndServiceTime() {
        Truck truck = new Truck();
        truck.setCurrentLocationLatitude(30.0);
        truck.setCurrentLocationLongitude(-97.0);
        trip.setTruck(truck);
        Load load = load();
        TripStop pickup = stop(load, "PICKUP", 1, "PENDING");
        pickup.setAppointmentStart(NOW.plusHours(3));
        stop(load, "DELIVERY", 2, "PENDING");

        var eta = service.tripEta(trip.getId(), 30);

        assertEquals("TRUCK_LOCATION", eta.startSource());
        assertEquals(NOW.plusHours(1), eta.stops().get(0).eta());
        // waits until 11:00, serves 30 minutes, drives one hour
        assertEquals(NOW.plusHours(4).plusMinutes(30), eta.stops().get(1).eta());
        assertNull(eta.stops().get(1).lateMinutes());
        assertEquals(new Coordinate(30.0, -97.0), matrixCalls.getFirst().getFirst());
    }

    @Test
    void longTripsAreRoutedInMatricesNoLargerThanTheConfiguredBound() {
        service = service(3);
        Load load = load();
        for (int i = 1; i <= 5; i++) stop(load, i == 5 ? "DELIVERY" : "PICKUP", i, "PENDING");

        var eta = service.tripEta(trip.getId(), null);

        assertTrue(matrixCalls.stream().allMatch(points -> points.size() <= 3));
        assertEquals(List.of(3, 3, 2), matrixCalls.stream().map(List::size).toList());
        assertEquals(NOW.plusHours(5), eta.stops().getLast().eta());
        assertTrue(eta.limitations().contains("START_LOCATION_INFERRED"));
    }

    @Test
    void anUnreachableLegLeavesThatStopAndTheRestWithoutEta() {
        doReturn(new DistanceMatrix(new double[][] {{0, 1, 1}, {1, 0, 1}, {1, 1, 0}}, new long[][] {
                    {0, 60, 60}, {60, 0, DistanceMatrix.UNREACHABLE_DURATION}, {60, 60, 0}
                }))
                .when(matrices)
                .matrix(any());
        Load load = load();
        stop(load, "PICKUP", 1, "PENDING");
        stop(load, "DELIVERY", 2, "PENDING");

        var eta = service.tripEta(trip.getId(), null);

        assertEquals(
                List.of("ROUTED", "UNAVAILABLE"),
                eta.stops().stream().map(s -> s.etaSource()).toList());
        assertTrue(eta.limitations().contains("ROUTE_UNREACHABLE"));
    }

    @Test
    void aClosedTripIsNotRouted() {
        trip.setStatus("CANCELLED");
        stop(load(), "PICKUP", 1, "PENDING");

        var eta = service.tripEta(trip.getId(), null);

        assertEquals("UNAVAILABLE", eta.stops().getFirst().etaSource());
        assertTrue(eta.limitations().contains("TRIP_CLOSED"));
        verify(matrices, never()).matrix(any());
    }

    @Test
    void loadEtaPicksItsOpenTripAndReportsPickupAndDelivery() {
        Load load = load();
        TripStop pickup = stop(load, "PICKUP", 1, "PENDING");
        stop(load, "DELIVERY", 2, "PENDING");
        when(loads.existsById(load.getId())).thenReturn(true);
        when(stops.findWithTripByLoadIdOrderByOrderAsc(load.getId())).thenReturn(List.of(pickup));

        var eta = service.loadEta(load.getId(), null);

        assertTrue(eta.available());
        assertEquals(trip.getId(), eta.tripId());
        assertEquals(NOW.plusHours(1), eta.pickupEta());
        assertEquals(NOW.plusHours(2), eta.deliveryEta());
        assertEquals("ROUTED", eta.deliveryEtaSource());
    }

    @Test
    void loadEtaExplainsWhyItIsUnavailable() {
        UUID offTrip = UUID.randomUUID();
        when(loads.existsById(offTrip)).thenReturn(true);
        when(stops.findWithTripByLoadIdOrderByOrderAsc(offTrip)).thenReturn(List.of());
        var none = service.loadEta(offTrip, null);
        assertFalse(none.available());
        assertEquals("LOAD_NOT_ON_TRIP", none.unavailableReason());

        Load load = load();
        TripStop pickup = stop(load, "PICKUP", 1, "PENDING");
        when(loads.existsById(load.getId())).thenReturn(true);
        when(stops.findWithTripByLoadIdOrderByOrderAsc(load.getId())).thenReturn(List.of(pickup));
        doThrow(new RoutingUnavailableException(RoutingUnavailableException.Reason.NOT_CONFIGURED, "no routing"))
                .when(matrices)
                .matrix(any());
        var unrouted = service.loadEta(load.getId(), null);
        assertFalse(unrouted.available());
        assertEquals("ROUTE_PROVIDER_NOT_CONFIGURED", unrouted.unavailableReason());

        ApiException tripError = assertThrows(ApiException.class, () -> service.tripEta(trip.getId(), null));
        assertEquals(503, tripError.getStatus().value());
        assertEquals(
                "SERVICE_MINUTES_INVALID",
                assertThrows(ApiException.class, () -> service.tripEta(trip.getId(), 241))
                        .getCode());
    }

    private TripStop stop(Load load, String type, int order, String status) {
        TripStop stop = new TripStop();
        stop.setId(UUID.randomUUID());
        stop.setTrip(trip);
        stop.setLoad(load);
        stop.setType(type);
        stop.setOrder(order);
        stop.setStatus(status);
        stop.setLocationLatitude(30.0 + order);
        stop.setLocationLongitude(-97.0 + order);
        tripStops.add(stop);
        return stop;
    }

    private static Load load() {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        return load;
    }
}
