package com.company.logicstic.service.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.routing.RouteObjective;
import com.company.logicstic.dto.routing.RoutePreviewRequest;
import com.company.logicstic.dto.routing.RoutePreviewView;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.routing.DistanceMatrix;
import com.company.logicstic.integration.routing.RoutingProperties;
import com.company.logicstic.integration.routing.RoutingUnavailableException;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Unit coverage for the read-only preview composition. Trip, stop and matrix data are synthetic
 * fixtures; the road matrix is mocked and the solver is the real implementation.
 */
class RoutePreviewServiceTest {

    private static final long T0 = 1_700_000_000L;

    private TripRepository trips;
    private TripStopRepository tripStops;
    private DistanceMatrixService matrices;
    private RoutePreviewService service;
    private Trip trip;
    private Truck truck;
    private RoutingProperties properties;

    @BeforeEach
    void setUp() {
        trips = mock(TripRepository.class);
        tripStops = mock(TripStopRepository.class);
        matrices = mock(DistanceMatrixService.class);
        properties = new RoutingProperties("", "driving", Duration.ofSeconds(1), 20, 25, 8, 2_000L);
        service = new RoutePreviewService(
                trips, tripStops, matrices, new RouteOptimizationSolver(), properties, Clock.systemUTC());

        truck = new Truck();
        truck.setVehicleCapacity(100);
        truck.setIsHazmatPlacarded(false);
        truck.setCurrentLocationLatitude(10.0);
        truck.setCurrentLocationLongitude(106.0);

        trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setVersion(7L);
        trip.setStatus("PLANNED");
        trip.setTruck(truck);

        when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
        when(matrices.providerName()).thenReturn("TEST_OSRM");
        when(matrices.providerProfile()).thenReturn("driving");
    }

    @Test
    void previewReturnsAPlanAndNeverPersistsAnything() {
        UUID loadId = UUID.randomUUID();
        Load load = load(loadId, 50, false);
        TripStop pickup = stop("PICKUP", "PENDING", 1, load, 10.1, 106.1);
        TripStop delivery = stop("DELIVERY", "PENDING", 2, load, 10.2, 106.2);
        givenStops(pickup, delivery);
        when(matrices.matrix(anyList())).thenReturn(matrix(new long[][] {
            {0, 100, 1_000},
            {100, 0, 100},
            {1_000, 100, 0}
        }));

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertTrue(view.feasible());
        assertEquals("FEASIBLE", view.status());
        assertEquals("TRUCK_LOCATION", view.startSource());
        assertEquals("TEST_OSRM", view.provider());
        assertEquals(3, view.matrixPoints());
        assertEquals(2, view.proposedOrder().size());
        assertEquals(1, view.proposedOrder().get(0).proposedSequence());
        assertEquals(2, view.proposedOrder().get(1).proposedSequence());
        assertEquals(64, view.previewFingerprint().length());
        assertEquals(200, view.totals().travelSeconds());
        assertEquals(2_000, view.totals().distanceMeters(), 0.0001);

        verify(trips, never()).save(any(Trip.class));
        verify(tripStops, never()).save(any(TripStop.class));
        verify(tripStops, never()).delete(any(TripStop.class));
        verify(tripStops, never()).saveAll(anyList());
    }

    @Test
    void capacityInKilogramsIsComparedWithTheLoadWeightsInPounds() {
        truck.setVehicleCapacity(20_000);
        Load tenTonnes = load(UUID.randomUUID(), 22_046.23, false);
        Load tenMore = load(UUID.randomUUID(), 22_046.23, false);
        givenStops(
                stop("PICKUP", "PENDING", 1, tenTonnes, 10.1, 106.1),
                stop("PICKUP", "PENDING", 2, tenMore, 10.1, 106.1),
                stop("DELIVERY", "PENDING", 3, tenTonnes, 10.2, 106.2),
                stop("DELIVERY", "PENDING", 4, tenMore, 10.2, 106.2));
        when(matrices.matrix(anyList())).thenReturn(matrix(new long[][] {
            {0, 10, 10, 1_000, 1_000},
            {10, 0, 0, 1_000, 1_000},
            {10, 0, 0, 1_000, 1_000},
            {1_000, 1_000, 1_000, 0, 0},
            {1_000, 1_000, 1_000, 0, 0}
        }));

        RoutePreviewView full = service.preview(trip.getId(), request(T0));

        assertEquals(44_092.45, full.capacityLbs());
        assertTrue(full.capacityEvaluated());
        // Both pickups before the first delivery: 20 t on a 20 t truck, although the pounds add up to 0.01 more.
        assertEquals(1_010, full.totals().travelSeconds());

        tenMore.setWeightLbs(22_068.28); // 10,010 kg
        assertTrue(service.preview(trip.getId(), request(T0)).totals().travelSeconds() > 2_000);
    }

    @Test
    void completedStopsKeepTheirObservedOrderAndTheClock() {
        UUID loadA = UUID.randomUUID();
        UUID loadB = UUID.randomUUID();
        TripStop locked = stop("PICKUP", "SERVICE_COMPLETED", 1, load(loadA, 40, false), 20.0, 120.0);
        locked.setDepartedAt(at(T0 + 5_000));
        TripStop pickup = stop("PICKUP", "PENDING", 2, load(loadB, 50, false), 10.1, 106.1);
        TripStop delivery = stop("DELIVERY", "PENDING", 3, load(loadB, 50, false), 10.2, 106.2);
        givenStops(locked, pickup, delivery);
        when(matrices.matrix(anyList())).thenReturn(matrix(new long[][] {
            {0, 100, 1_000},
            {100, 0, 100},
            {1_000, 100, 0}
        }));

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertTrue(view.feasible());
        assertEquals("LAST_LOCKED_STOP", view.startSource());
        assertEquals(T0 + 5_000, view.planningStart().toEpochSecond());
        assertEquals(locked.getId(), view.proposedOrder().get(0).stopId());
        assertTrue(view.proposedOrder().get(0).locked());
        assertEquals(1, view.proposedOrder().get(0).proposedSequence());
        assertEquals(pickup.getId(), view.proposedOrder().get(1).stopId());
        assertEquals(2, view.proposedOrder().get(1).proposedSequence());
        assertEquals(delivery.getId(), view.proposedOrder().get(2).stopId());
        assertEquals(3, view.proposedOrder().get(2).proposedSequence());
    }

    @Test
    void completedOrCancelledTripsAreNotReplanned() {
        trip.setStatus("COMPLETED");

        ApiException exception = assertThrows(ApiException.class, () -> service.preview(trip.getId(), request(T0)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals("TRIP_IMMUTABLE_STATUS", exception.getCode());
    }

    @Test
    void unknownTripIsNotFound() {
        when(trips.findById(any(UUID.class))).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.preview(UUID.randomUUID(), request(T0)));
    }

    @Test
    void tripWithoutPendingStopsIsFeasibleWithoutCallingTheProvider() {
        TripStop done = stop("DELIVERY", "DEPARTED", 1, load(UUID.randomUUID(), 10, false), 10.1, 106.1);
        givenStops(done);

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertTrue(view.feasible());
        assertTrue(view.limitations().contains("NO_PENDING_STOPS"));
        assertEquals("NONE", view.provider());
        assertEquals(1, view.proposedOrder().size());
        verify(matrices, never()).matrix(anyList());
    }

    @Test
    void hazmatWithoutAPlacardedTruckIsInfeasibleEvenBeforeRouting() {
        TripStop pickup = stop("PICKUP", "PENDING", 1, load(UUID.randomUUID(), 10, true), 10.1, 106.1);
        givenStops(pickup);

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertFalse(view.feasible());
        assertEquals("INFEASIBLE", view.status());
        assertTrue(view.violations().stream().anyMatch(v -> "HAZMAT_TRUCK_NOT_PLACARDED".equals(v.code())));
        verify(matrices, never()).matrix(anyList());
    }

    @Test
    void stopLimitIsEnforcedInsteadOfTruncatingTheTrip() {
        properties = new RoutingProperties("", "driving", Duration.ofSeconds(1), 2, 3, 2, 2_000L);
        service = new RoutePreviewService(
                trips, tripStops, matrices, new RouteOptimizationSolver(), properties, Clock.systemUTC());
        givenStops(
                stop("PICKUP", "PENDING", 1, load(UUID.randomUUID(), 10, false), 10.1, 106.1),
                stop("PICKUP", "PENDING", 2, load(UUID.randomUUID(), 10, false), 10.2, 106.2),
                stop("PICKUP", "PENDING", 3, load(UUID.randomUUID(), 10, false), 10.3, 106.3));

        ApiException exception = assertThrows(ApiException.class, () -> service.preview(trip.getId(), request(T0)));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
        assertEquals("ROUTE_PLAN_TOO_MANY_STOPS", exception.getCode());
        verify(matrices, never()).matrix(anyList());
    }

    @Test
    void invalidCoordinatesAreRejected() {
        givenStops(stop("PICKUP", "PENDING", 1, load(UUID.randomUUID(), 10, false), 999.0, 106.1));

        ApiException exception = assertThrows(ApiException.class, () -> service.preview(trip.getId(), request(T0)));

        assertEquals("ROUTE_PLAN_COORDINATES_INVALID", exception.getCode());
        verify(matrices, never()).matrix(anyList());
    }

    @Test
    void deliveryWithoutPickupIsReportedAsInfeasible() {
        givenStops(stop("DELIVERY", "PENDING", 1, load(UUID.randomUUID(), 10, false), 10.1, 106.1));

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertFalse(view.feasible());
        assertTrue(view.violations().stream().anyMatch(v -> "PICKUP_STOP_MISSING".equals(v.code())));
        verify(matrices, never()).matrix(anyList());
    }

    @Test
    void appointmentWindowMissIsSurfacedFromThePreview() {
        Load load = load(UUID.randomUUID(), 10, false);
        TripStop stop = stop("PICKUP", "PENDING", 1, load, 10.1, 106.1);
        stop.setAppointmentEnd(at(T0 + 50));
        givenStops(stop);
        when(matrices.matrix(anyList())).thenReturn(matrix(new long[][] {{0, 100}, {100, 0}}));

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertFalse(view.feasible());
        assertTrue(view.violations().stream().anyMatch(v -> "TIME_WINDOW_MISSED".equals(v.code())));
    }

    @Test
    void providerFailureMapsToBadGateway() {
        Load load = load(UUID.randomUUID(), 10, false);
        givenStops(stop("PICKUP", "PENDING", 1, load, 10.1, 106.1));
        when(matrices.matrix(anyList()))
                .thenThrow(new RoutingUnavailableException(
                        RoutingUnavailableException.Reason.UNAVAILABLE, "Road routing provider is unavailable"));

        ApiException exception = assertThrows(ApiException.class, () -> service.preview(trip.getId(), request(T0)));

        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatus());
        assertEquals("ROUTE_PROVIDER_UNAVAILABLE", exception.getCode());
    }

    @Test
    void missingProviderConfigurationMapsToServiceUnavailable() {
        Load load = load(UUID.randomUUID(), 10, false);
        givenStops(stop("PICKUP", "PENDING", 1, load, 10.1, 106.1));
        when(matrices.matrix(anyList()))
                .thenThrow(new RoutingUnavailableException(
                        RoutingUnavailableException.Reason.NOT_CONFIGURED, "No road routing provider is configured"));

        ApiException exception = assertThrows(ApiException.class, () -> service.preview(trip.getId(), request(T0)));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
        assertEquals("ROUTE_PROVIDER_NOT_CONFIGURED", exception.getCode());
    }

    @Test
    void capacityIsNotClaimedWithoutATruckOrAUsableStartLocation() {
        trip.setTruck(null);
        UUID loadId = UUID.randomUUID();
        Load load = load(loadId, 50, false);
        givenStops(stop("PICKUP", "PENDING", 1, load, 10.1, 106.1), stop("DELIVERY", "PENDING", 2, load, 10.2, 106.2));
        when(matrices.matrix(anyList())).thenReturn(matrix(new long[][] {
            {0, 0, 100},
            {0, 0, 100},
            {100, 100, 0}
        }));

        RoutePreviewView view = service.preview(trip.getId(), request(T0));

        assertTrue(view.feasible());
        assertFalse(view.capacityEvaluated());
        assertEquals("FIRST_PENDING_STOP", view.startSource());
        assertTrue(view.limitations().contains("CAPACITY_NOT_EVALUATED"));
        assertTrue(view.limitations().contains("START_LOCATION_INFERRED"));
    }

    private void givenStops(TripStop... stops) {
        when(tripStops.findByTripIdOrderByOrderAsc(trip.getId())).thenReturn(List.of(stops));
    }

    private static RoutePreviewRequest request(long departureEpochSecond) {
        return new RoutePreviewRequest(RouteObjective.MIN_DURATION, at(departureEpochSecond), 0, true);
    }

    private static OffsetDateTime at(long epochSecond) {
        return OffsetDateTime.ofInstant(Instant.ofEpochSecond(epochSecond), ZoneOffset.UTC);
    }

    private static Load load(UUID id, double weight, boolean hazmat) {
        Load load = new Load();
        load.setId(id);
        load.setWeightLbs(weight);
        load.setIsHazmat(hazmat);
        return load;
    }

    private static TripStop stop(String type, String status, int order, Load load, double latitude, double longitude) {
        TripStop stop = new TripStop();
        stop.setId(UUID.randomUUID());
        stop.setType(type);
        stop.setStatus(status);
        stop.setOrder(order);
        stop.setLoad(load);
        stop.setLocationLatitude(latitude);
        stop.setLocationLongitude(longitude);
        return stop;
    }

    private static DistanceMatrix matrix(long[][] durations) {
        int size = durations.length;
        double[][] distances = new double[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                distances[i][j] = durations[i][j] * 10.0;
            }
        }
        return new DistanceMatrix(distances, durations);
    }
}
