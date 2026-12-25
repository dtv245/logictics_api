package com.company.logicstic.service.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.trip.AttachLoadToTripRequest;
import com.company.logicstic.dto.trip.CreateTripRequest;
import com.company.logicstic.dto.trip.TripView;
import com.company.logicstic.dto.trip.UpdateTripRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TripPlacementServiceTest {

    private final TripRepository trips = mock(TripRepository.class);
    private final TripStopRepository stops = mock(TripStopRepository.class);
    private final TripService tripService = mock(TripService.class);
    private final TripStopPlanningService planning = mock(TripStopPlanningService.class);
    private final TripPlacementService placement = new TripPlacementService(
            trips,
            stops,
            mock(TripDriverAssignmentRepository.class),
            new TripLoads(stops, mock(LoadRepository.class)),
            tripService,
            planning,
            Clock.systemUTC());
    private final Load load = new Load();
    private final Truck truck = new Truck();

    @BeforeEach
    void setUp() {
        load.setId(UUID.randomUUID());
        load.setName("Cement to Can Tho");
        load.setDistance(105.0);
        load.setRequestedPickupDate(OffsetDateTime.parse("2027-01-05T08:00:00Z"));
        load.setRequestedDeliveryDate(OffsetDateTime.parse("2027-01-06T18:00:00Z"));
        truck.setId(UUID.randomUUID());
    }

    @Test
    void theLoadsOwnTripGetsTheTruckWhenItHasNone() {
        Trip own = trip(4L);
        when(stops.findWithTripByLoadIdOrderByOrderAsc(load.getId())).thenReturn(List.of(stop(own, null, null)));

        assertEquals(own.getId(), placement.place(load, truck));

        verify(tripService)
                .update(own.getId(), new UpdateTripRequest(4L, own.getName(), 80.0, "PLANNED", truck.getId()));
        verifyNoInteractions(planning);
    }

    @Test
    void aTripTheTruckIsPlannedForOnTheSameDaysTakesTheLoad() {
        Trip nextMonth = trip(1L), sameDays = trip(7L);
        when(trips.findPlannedByTruckId(truck.getId())).thenReturn(List.of(nextMonth, sameDays));
        planned(nextMonth, "2027-02-05T08:00:00Z", "2027-02-06T18:00:00Z");
        planned(sameDays, "2027-01-06T06:00:00Z", "2027-01-08T18:00:00Z");

        assertEquals(sameDays.getId(), placement.place(load, truck));

        verify(planning).attachLoad(sameDays.getId(), attach(7L));
        verify(tripService, never()).create(any());
    }

    @Test
    void aTripWithoutStopsOrTimesTakesTheLoadToo() {
        Trip empty = trip(2L);
        when(trips.findPlannedByTruckId(truck.getId())).thenReturn(List.of(empty));
        assertEquals(empty.getId(), placement.place(load, truck));

        when(stops.findByTripIdOrderByOrderAsc(empty.getId())).thenReturn(List.of(stop(empty, null, null)));
        assertEquals(empty.getId(), placement.place(load, truck));
    }

    @Test
    void otherwiseANewTripIsMadeForTheLoad() {
        Trip nextMonth = trip(1L), created = trip(0L);
        when(trips.findPlannedByTruckId(truck.getId())).thenReturn(List.of(nextMonth));
        planned(nextMonth, "2027-02-05T08:00:00Z", "2027-02-06T18:00:00Z");
        when(tripService.create(new CreateTripRequest("Cement to Can Tho", 105.0, "PLANNED", truck.getId())))
                .thenReturn(TripView.from(created));

        assertEquals(created.getId(), placement.place(load, truck));

        verify(planning).attachLoad(created.getId(), attach(0L));
    }

    private AttachLoadToTripRequest attach(long version) {
        return new AttachLoadToTripRequest(load.getId(), null, null, null, null, version);
    }

    private void planned(Trip trip, String pickup, String delivery) {
        when(stops.findByTripIdOrderByOrderAsc(trip.getId()))
                .thenReturn(List.of(stop(trip, pickup, null), stop(trip, null, delivery)));
    }

    private static TripStop stop(Trip trip, String from, String to) {
        TripStop stop = new TripStop();
        stop.setTrip(trip);
        stop.setAppointmentStart(from == null ? null : OffsetDateTime.parse(from));
        stop.setAppointmentEnd(to == null ? null : OffsetDateTime.parse(to));
        return stop;
    }

    private static Trip trip(long version) {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setVersion(version);
        trip.setName("Trip v" + version);
        trip.setTotalDistance(80.0);
        trip.setStatus("PLANNED");
        return trip;
    }
}
