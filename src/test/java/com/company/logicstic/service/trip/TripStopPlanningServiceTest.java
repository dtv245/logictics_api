package com.company.logicstic.service.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import java.math.BigDecimal;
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

    private static final double TWELVE_TONNES = 26_455.47;

    private final TripRepository trips = mock(TripRepository.class);
    private final TripStopRepository stops = mock(TripStopRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final TripStopPlanningService service =
            new TripStopPlanningService(trips, stops, loads, new TripLoads(stops, loads), entityManager);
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
    void attachNamesEveryMissingAddressField() {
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
    }

    @Test
    void aLoadHasTheTripsTruckFromAttachToDetach() {
        Truck truck = truck(20_000);
        trip.setTruck(truck);
        Load load = load();
        load.setAssignedTruck(truck(5_000)); // chosen on the load itself, before trips decided it
        when(loads.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));
        removeDeletedStops();

        service.attachLoad(trip.getId(), attach(load.getId(), 3L));
        assertEquals("ASSIGNED", load.getStatus());
        assertSame(truck, load.getAssignedTruck());

        service.detachLoad(trip.getId(), load.getId(), 4L);
        assertEquals("DRAFT", load.getStatus());
        assertNull(load.getAssignedTruck());
    }

    @Test
    void aLoadIsAssignedOnATripThatHasNoTruckYetAndKeepsALaterStatus() {
        Load waiting = load(), moving = load();
        moving.setStatus("IN_TRANSIT");
        when(loads.findByIdForUpdate(waiting.getId())).thenReturn(Optional.of(waiting));
        when(loads.findByIdForUpdate(moving.getId())).thenReturn(Optional.of(moving));

        service.attachLoad(trip.getId(), attach(waiting.getId(), 3L));
        service.attachLoad(trip.getId(), attach(moving.getId(), 4L));

        assertEquals("ASSIGNED", waiting.getStatus());
        assertNull(waiting.getAssignedTruck());
        assertEquals("IN_TRANSIT", moving.getStatus());
    }

    @Test
    void theTripsTruckMustBeAbleToCarryTheNewPlan() {
        trip.setTruck(truck(20_000));
        Load first = load(), second = load();
        first.setWeightLbs(TWELVE_TONNES);
        second.setWeightLbs(TWELVE_TONNES);
        when(loads.findByIdForUpdate(first.getId())).thenReturn(Optional.of(first));
        when(loads.findByIdForUpdate(second.getId())).thenReturn(Optional.of(second));

        // One after the other fits; both on board at once does not.
        service.attachLoad(trip.getId(), attach(first.getId(), 3L));
        service.attachLoad(trip.getId(), attach(second.getId(), 4L));
        List<UUID> ids = saved.stream().map(TripStop::getId).toList();
        ApiException tooHeavy = assertThrows(
                ApiException.class,
                () -> service.reorder(
                        trip.getId(),
                        new ReorderTripStopsRequest(List.of(ids.get(0), ids.get(2), ids.get(1), ids.get(3)), 5L)));
        assertEquals("TRUCK_CAPACITY_EXCEEDED", tooHeavy.getCode());
        assertEquals(new BigDecimal("24000.00"), tooHeavy.getParams().get("weightKg"));
        assertEquals(20_000, tooHeavy.getParams().get("capacityKg"));

        Load heavy = load(), hazmat = load(), any = load();
        heavy.setWeightLbs(2 * TWELVE_TONNES);
        hazmat.setIsHazmat(true);
        when(loads.findByIdForUpdate(heavy.getId())).thenReturn(Optional.of(heavy));
        when(loads.findByIdForUpdate(hazmat.getId())).thenReturn(Optional.of(hazmat));
        when(loads.findByIdForUpdate(any.getId())).thenReturn(Optional.of(any));
        assertCode("TRUCK_CAPACITY_EXCEEDED", () -> service.attachLoad(trip.getId(), attach(heavy.getId(), 5L)));
        assertCode("TRUCK_HAZMAT_INCOMPATIBLE", () -> service.attachLoad(trip.getId(), attach(hazmat.getId(), 5L)));
        trip.getTruck().setStatus("MAINTENANCE");
        assertCode("TRUCK_UNAVAILABLE", () -> service.attachLoad(trip.getId(), attach(any.getId(), 5L)));
        assertEquals(4, saved.size());
        assertEquals("OPEN", any.getStatus());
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
        removeDeletedStops();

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

    private void removeDeletedStops() {
        doAnswer(call -> {
                    call.<Iterable<TripStop>>getArgument(0).forEach(saved::remove);
                    return null;
                })
                .when(stops)
                .deleteAll(any());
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

    private static Truck truck(int capacityKg) {
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setStatus("AVAILABLE");
        truck.setVehicleCapacity(capacityKg);
        return truck;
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
