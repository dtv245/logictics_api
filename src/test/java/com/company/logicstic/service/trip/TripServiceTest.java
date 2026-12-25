package com.company.logicstic.service.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.trip.UpdateTripRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.TripMapper;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.repository.TruckRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What changing a trip does to the loads on it. */
class TripServiceTest {

    private final TripRepository trips = mock(TripRepository.class);
    private final TruckRepository trucks = mock(TruckRepository.class);
    private final TripStopRepository stops = mock(TripStopRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final TripService service = new TripService(
            trips,
            trucks,
            mock(TripMapper.class),
            mock(TripDriverAssignmentRepository.class),
            stops,
            new TripLoads(stops, loads));
    private final List<TripStop> plan = new ArrayList<>();
    private final Truck oldTruck = truck(20_000);
    private final Truck newTruck = truck(20_000);
    private Trip trip;

    @BeforeEach
    void setUp() {
        trip = trip("PLANNED");
        trip.setTruck(oldTruck);
        when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
        when(trips.saveAndFlush(trip)).thenReturn(trip);
        when(stops.findByTripIdOrderByOrderAsc(trip.getId())).thenReturn(plan);
    }

    @Test
    void anotherTruckReachesEveryLoadThatIsNotFinished() {
        Load assigned = onTrip("ASSIGNED", "PENDING");
        Load moving = onTrip("IN_TRANSIT", "DEPARTED");
        Load delivered = onTrip("DELIVERED", "DEPARTED");

        update("PLANNED", newTruck);

        assertSame(newTruck, assigned.getAssignedTruck());
        assertSame(newTruck, moving.getAssignedTruck());
        assertEquals("IN_TRANSIT", moving.getStatus());
        assertSame(oldTruck, delivered.getAssignedTruck());

        update("PLANNED", null);

        assertNull(assigned.getAssignedTruck());
        assertEquals("ASSIGNED", assigned.getStatus());
    }

    @Test
    void aTruckThatCannotCarryTheLoadsIsRefused() {
        onTrip("ASSIGNED", "PENDING").setWeightLbs(26_455.47); // 12 t
        newTruck.setVehicleCapacity(10_000);
        assertCode("TRUCK_CAPACITY_EXCEEDED", newTruck);

        newTruck.setVehicleCapacity(20_000);
        newTruck.setStatus("OUT_OF_SERVICE");
        assertCode("TRUCK_UNAVAILABLE", newTruck);

        plan.clear();
        update("PLANNED", newTruck); // nothing on the trip yet: planned as before
    }

    @Test
    void cancellingReleasesTheLoadsNobodyStartedOn() {
        Load waiting = onTrip("ASSIGNED", "PENDING");
        Load onBoard = onTrip("PICKED_UP", "DEPARTED");

        update("CANCELLED", oldTruck);

        assertEquals("DRAFT", waiting.getStatus());
        assertNull(waiting.getAssignedTruck());
        assertEquals("PICKED_UP", onBoard.getStatus());
        assertSame(oldTruck, onBoard.getAssignedTruck());
    }

    @Test
    void anUpdateThatDoesNotConcernTheLoadsLeavesThemAlone() {
        Load load = onTrip("ASSIGNED", "PENDING");
        oldTruck.setStatus("MAINTENANCE"); // only a new truck is checked

        update("ACTIVE", oldTruck);
        verify(stops, never()).findByTripIdOrderByOrderAsc(any());

        update("COMPLETED", oldTruck);
        assertEquals("ASSIGNED", load.getStatus());
        assertSame(oldTruck, load.getAssignedTruck());
        verify(loads, never()).save(any());
    }

    @Test
    void openingACancelledTripAgainTakesItsLoadsBackUnlessOneIsOnAnotherTrip() {
        trip.setStatus("CANCELLED");
        Load load = onTrip("DRAFT", "PENDING");
        load.setAssignedTruck(null);
        TripStop elsewhere = new TripStop();
        elsewhere.setTrip(trip("ACTIVE"));
        when(stops.findWithTripByLoadIdOrderByOrderAsc(load.getId())).thenReturn(List.of(elsewhere));
        assertCode("LOAD_ON_ANOTHER_TRIP", oldTruck);

        trip.setStatus("CANCELLED");
        elsewhere.getTrip().setStatus("COMPLETED");
        update("PLANNED", oldTruck);
        assertEquals("ASSIGNED", load.getStatus());
        assertSame(oldTruck, load.getAssignedTruck());
    }

    private void assertCode(String code, Truck truck) {
        assertEquals(
                code,
                assertThrows(ApiException.class, () -> update("PLANNED", truck)).getCode());
        trip.setTruck(oldTruck); // the transaction would have rolled this back
    }

    private void update(String status, Truck truck) {
        if (truck != null) {
            when(trucks.findById(truck.getId())).thenReturn(Optional.of(truck));
        }
        service.update(
                trip.getId(), new UpdateTripRequest(1L, "Trip", 10.0, status, truck == null ? null : truck.getId()));
    }

    private Load onTrip(String status, String stopStatus) {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        load.setStatus(status);
        load.setAssignedTruck(oldTruck);
        for (String type : List.of("PICKUP", "DELIVERY")) {
            TripStop stop = new TripStop();
            stop.setTrip(trip);
            stop.setLoad(load);
            stop.setType(type);
            stop.setStatus(stopStatus);
            plan.add(stop);
        }
        return load;
    }

    private static Trip trip(String status) {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setVersion(1L);
        trip.setStatus(status);
        return trip;
    }

    private static Truck truck(int capacityKg) {
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setStatus("AVAILABLE");
        truck.setVehicleCapacity(capacityKg);
        return truck;
    }
}
