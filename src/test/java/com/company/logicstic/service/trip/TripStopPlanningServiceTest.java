package com.company.logicstic.service.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.trip.AttachLoadToTripRequest;
import com.company.logicstic.dto.trip.ReorderTripStopsRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.dao.DataIntegrityViolationException;

class TripStopPlanningServiceTest {

    private final TripRepository trips = mock(TripRepository.class);
    private final TripStopRepository stops = mock(TripStopRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final TripStopPlanningService service = new TripStopPlanningService(trips, stops, loads, entityManager);
    private final List<TripStop> saved = new ArrayList<>();
    private Trip trip;

    @BeforeEach
    void setUp() {
        trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setStatus("PLANNED");
        trip.setVersion(3L);
        when(trips.findByIdForUpdate(trip.getId())).thenReturn(Optional.of(trip));
        when(stops.findByTripIdOrderByOrderAsc(trip.getId())).thenAnswer(call -> List.copyOf(saved));
        when(stops.findWithTripByLoadIdOrderByOrderAsc(any())).thenReturn(List.of());
        when(stops.saveAll(any())).thenAnswer(call -> {
            for (TripStop stop : call.<Iterable<TripStop>>getArgument(0)) {
                if (stop.getId() == null) {
                    stop.setId(UUID.randomUUID());
                    saved.add(stop);
                }
            }
            saved.sort(Comparator.comparing(TripStop::getOrder));
            return call.getArgument(0);
        });
        doAnswer(call -> {
                    trip.setVersion(trip.getVersion() + 1);
                    return null;
                })
                .when(entityManager)
                .lock(trip, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    @Test
    void attachAppendsPickupAtOriginAndDeliveryAtDestinationAndRaisesTheTripVersion() {
        Load existing = load();
        saved.add(stop(existing, "PICKUP", 1, "DEPARTED"));
        Load load = load();
        when(loads.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));

        var plan = service.attachLoad(trip.getId(), attach(load.getId(), 3L));

        assertEquals(4L, plan.tripVersion());
        assertEquals(3, plan.stops().size());
        var pickup = plan.stops().get(1);
        var delivery = plan.stops().get(2);
        assertEquals(
                List.of("PICKUP", 2, "PENDING", "1 Origin St", load.getRequestedPickupDate()),
                List.of(
                        pickup.type(),
                        pickup.order(),
                        pickup.status(),
                        pickup.addressLine1(),
                        pickup.appointmentStart()));
        assertEquals(
                List.of("DELIVERY", 3, "Dest City", load.getRequestedDeliveryDate()),
                List.of(delivery.type(), delivery.order(), delivery.addressCity(), delivery.appointmentEnd()));
        assertEquals(load.getId(), delivery.loadId());
        verify(entityManager).lock(trip, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    @Test
    void attachRejectsAStaleVersionAClosedTripAndAFinalLoad() {
        Load load = load();
        when(loads.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));
        assertCode("VERSION_CONFLICT", () -> service.attachLoad(trip.getId(), attach(load.getId(), 2L)));

        load.setStatus("DELIVERED");
        assertCode("LOAD_IMMUTABLE_STATUS", () -> service.attachLoad(trip.getId(), attach(load.getId(), 3L)));

        trip.setStatus("COMPLETED");
        assertCode("TRIP_IMMUTABLE_STATUS", () -> service.attachLoad(trip.getId(), attach(load.getId(), 3L)));
        verify(stops, never()).saveAll(any());
    }

    @Test
    void aLoadCanBeOnOnlyOneOpenTrip() {
        Load load = load();
        when(loads.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));
        Trip other = new Trip();
        other.setId(UUID.randomUUID());
        other.setStatus("ACTIVE");
        TripStop onOther = stop(load, "PICKUP", 1, "PENDING");
        onOther.setTrip(other);
        when(stops.findWithTripByLoadIdOrderByOrderAsc(load.getId())).thenReturn(List.of(onOther));
        assertCode("LOAD_ON_ANOTHER_TRIP", () -> service.attachLoad(trip.getId(), attach(load.getId(), 3L)));

        onOther.setTrip(trip);
        assertCode("LOAD_ALREADY_ON_TRIP", () -> service.attachLoad(trip.getId(), attach(load.getId(), 3L)));

        Trip closed = new Trip();
        closed.setId(UUID.randomUUID());
        closed.setStatus("COMPLETED");
        onOther.setTrip(closed);
        assertEquals(
                2,
                service.attachLoad(trip.getId(), attach(load.getId(), 3L))
                        .stops()
                        .size());
    }

    @Test
    void attachNamesEveryMissingAddressFieldAndChecksTheTruck() {
        Load load = load();
        load.setOriginAddressLine1(" ");
        load.setDestinationLocationLatitude(null);
        when(loads.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));
        ApiException incomplete =
                assertThrows(ApiException.class, () -> service.attachLoad(trip.getId(), attach(load.getId(), 3L)));
        assertEquals("LOAD_ADDRESS_INCOMPLETE", incomplete.getCode());
        assertEquals(
                List.of("originAddressLine1", "destinationLocationLatitude"),
                incomplete.getParams().get("missing"));

        Truck a = new Truck();
        a.setId(UUID.randomUUID());
        Truck b = new Truck();
        b.setId(UUID.randomUUID());
        trip.setTruck(a);
        Load other = load();
        other.setAssignedTruck(b);
        when(loads.findByIdForUpdate(other.getId())).thenReturn(Optional.of(other));
        assertCode("TRIP_TRUCK_MISMATCH", () -> service.attachLoad(trip.getId(), attach(other.getId(), 3L)));
    }

    @Test
    void reorderRenumbersInTheRequestedOrder() {
        Load first = load(), second = load();
        TripStop p1 = stop(first, "PICKUP", 1, "PENDING"), d1 = stop(first, "DELIVERY", 2, "PENDING");
        TripStop p2 = stop(second, "PICKUP", 3, "PENDING"), d2 = stop(second, "DELIVERY", 4, "PENDING");
        saved.addAll(List.of(p1, d1, p2, d2));

        var plan = service.reorder(
                trip.getId(), new ReorderTripStopsRequest(List.of(p2.getId(), p1.getId(), d2.getId(), d1.getId()), 3L));

        assertEquals(
                List.of(p2.getId(), p1.getId(), d2.getId(), d1.getId()),
                plan.stops().stream().map(s -> s.id()).toList());
        assertEquals(
                List.of(1, 2, 3, 4), plan.stops().stream().map(s -> s.order()).toList());
        assertEquals(4L, plan.tripVersion());
    }

    @Test
    void reorderRejectsAnIncompleteListAMovedStartedStopAndADeliveryBeforeItsPickup() {
        Load first = load(), second = load();
        TripStop p1 = stop(first, "PICKUP", 1, "ARRIVED"), d1 = stop(first, "DELIVERY", 2, "PENDING");
        TripStop p2 = stop(second, "PICKUP", 3, "PENDING"), d2 = stop(second, "DELIVERY", 4, "PENDING");
        saved.addAll(List.of(p1, d1, p2, d2));

        ApiException mismatch = assertThrows(
                ApiException.class,
                () -> service.reorder(
                        trip.getId(),
                        new ReorderTripStopsRequest(
                                List.of(p1.getId(), d1.getId(), d1.getId(), UUID.randomUUID()), 3L)));
        assertEquals("STOP_ORDER_MISMATCH", mismatch.getCode());
        assertEquals(List.of(p2.getId(), d2.getId()), mismatch.getParams().get("missing"));
        assertEquals(List.of(d1.getId()), mismatch.getParams().get("duplicate"));

        assertCode(
                "LOCKED_STOP_MOVED",
                () -> service.reorder(
                        trip.getId(),
                        new ReorderTripStopsRequest(List.of(p2.getId(), p1.getId(), d1.getId(), d2.getId()), 3L)));
        assertCode(
                "PICKUP_AFTER_DELIVERY",
                () -> service.reorder(
                        trip.getId(),
                        new ReorderTripStopsRequest(List.of(p1.getId(), d1.getId(), d2.getId(), p2.getId()), 3L)));
        assertEquals(List.of(1, 2, 3, 4), saved.stream().map(TripStop::getOrder).toList());
    }

    @Test
    void detachRemovesOnlyPendingStopsOfTheLoadAndRenumbersTheRest() {
        Load first = load(), second = load();
        TripStop p1 = stop(first, "PICKUP", 1, "PENDING"), d1 = stop(first, "DELIVERY", 2, "PENDING");
        TripStop p2 = stop(second, "PICKUP", 3, "PENDING"), d2 = stop(second, "DELIVERY", 4, "PENDING");
        saved.addAll(List.of(p1, d1, p2, d2));
        doAnswer(call -> {
                    call.<Iterable<TripStop>>getArgument(0).forEach(saved::remove);
                    return null;
                })
                .when(stops)
                .deleteAll(any());

        var plan = service.detachLoad(trip.getId(), first.getId(), 3L);

        verify(stops).deleteAll(List.of(p1, d1));
        assertEquals(
                List.of(p2.getId(), d2.getId()),
                plan.stops().stream().map(s -> s.id()).toList());
        assertEquals(List.of(1, 2), plan.stops().stream().map(s -> s.order()).toList());

        assertCode("LOAD_NOT_ON_TRIP", () -> service.detachLoad(trip.getId(), first.getId(), 4L));
        p2.setStatus("ARRIVED");
        assertCode("TRIP_STOP_HISTORY_PROTECTED", () -> service.detachLoad(trip.getId(), second.getId(), 4L));
    }

    @Test
    void detachOfStopsReferencedByEventsIsAConflict() {
        Load load = load();
        saved.addAll(List.of(stop(load, "PICKUP", 1, "PENDING"), stop(load, "DELIVERY", 2, "PENDING")));
        doThrow(new DataIntegrityViolationException("fk_load_events_trip_stop"))
                .when(stops)
                .flush();

        assertCode("TRIP_STOP_HISTORY_PROTECTED", () -> service.detachLoad(trip.getId(), load.getId(), 3L));
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    private static AttachLoadToTripRequest attach(UUID loadId, long version) {
        return new AttachLoadToTripRequest(loadId, null, null, null, null, version);
    }

    private TripStop stop(Load load, String type, int order, String status) {
        TripStop stop = new TripStop();
        stop.setId(UUID.randomUUID());
        stop.setTrip(trip);
        stop.setLoad(load);
        stop.setType(type);
        stop.setOrder(order);
        stop.setStatus(status);
        return stop;
    }

    private static Load load() {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        load.setStatus("OPEN");
        load.setRequestedPickupDate(OffsetDateTime.parse("2026-12-21T08:00:00Z"));
        load.setRequestedDeliveryDate(OffsetDateTime.parse("2026-12-22T18:00:00Z"));
        load.setOriginAddressLine1("1 Origin St");
        load.setOriginAddressCity("Origin City");
        load.setOriginAddressState("TX");
        load.setOriginAddressZipCode("75001");
        load.setOriginAddressCountry("US");
        load.setOriginLocationLatitude(32.9);
        load.setOriginLocationLongitude(-96.8);
        load.setDestinationAddressLine1("9 Dest Ave");
        load.setDestinationAddressCity("Dest City");
        load.setDestinationAddressState("TX");
        load.setDestinationAddressZipCode("77001");
        load.setDestinationAddressCountry("US");
        load.setDestinationLocationLatitude(29.7);
        load.setDestinationLocationLongitude(-95.3);
        return load;
    }
}
