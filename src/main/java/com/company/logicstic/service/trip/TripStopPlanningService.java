package com.company.logicstic.service.trip;

import com.company.logicstic.common.ExpectedVersionGuard;
import com.company.logicstic.dto.trip.AttachLoadToTripRequest;
import com.company.logicstic.dto.trip.ReorderTripStopsRequest;
import com.company.logicstic.dto.trip.TripStopPlanView;
import com.company.logicstic.dto.trip.TripStopView;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ErrorCode;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plans a trip's stops: puts a load on a trip (pickup + delivery stops), takes it off again, and
 * saves a stop order. Each change locks the trip row, checks the caller's {@code expectedVersion} and
 * raises the trip version, so a stale screen or route preview cannot overwrite a newer plan.
 */
@Service
@RequiredArgsConstructor
public class TripStopPlanningService {

    static final Set<String> CLOSED_TRIP_STATUSES = Set.of("COMPLETED", "CANCELLED");
    static final Set<String> FINAL_LOAD_STATUSES = Set.of("DELIVERED", "CANCELLED", "COMPLETED");
    static final String PICKUP = "PICKUP";
    static final String DELIVERY = "DELIVERY";
    static final String PENDING = "PENDING";

    private final TripRepository trips;
    private final TripStopRepository stops;
    private final LoadRepository loads;
    private final EntityManager entityManager;

    @Transactional
    public TripStopPlanView attachLoad(UUID tripId, AttachLoadToTripRequest request) {
        Trip trip = lockEditableTrip(tripId, request.expectedVersion());
        Load load = loads.findByIdForUpdate(request.loadId())
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + request.loadId()));
        if (isOneOf(load.getStatus(), FINAL_LOAD_STATUSES)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCode.LOAD_IMMUTABLE_STATUS.code(),
                    "A load in final status cannot be put on a trip: " + load.getStatus(),
                    Map.of("status", load.getStatus()));
        }
        for (TripStop existing : stops.findWithTripByLoadIdOrderByOrderAsc(load.getId())) {
            Trip other = existing.getTrip();
            if (other.getId().equals(trip.getId())) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "LOAD_ALREADY_ON_TRIP",
                        "The load is already on this trip",
                        Map.of("loadId", load.getId(), "tripId", trip.getId()));
            }
            if (!isOneOf(other.getStatus(), CLOSED_TRIP_STATUSES)) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "LOAD_ON_ANOTHER_TRIP",
                        "The load is already on another open trip",
                        Map.of("loadId", load.getId(), "tripId", other.getId()));
            }
        }
        if (trip.getTruck() != null
                && load.getAssignedTruck() != null
                && !trip.getTruck().getId().equals(load.getAssignedTruck().getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "TRIP_TRUCK_MISMATCH",
                    "The load is assigned to a different truck than the trip",
                    Map.of(
                            "tripTruckId",
                            trip.getTruck().getId(),
                            "loadTruckId",
                            load.getAssignedTruck().getId()));
        }
        requireCompleteAddresses(load);

        OffsetDateTime pickupStart = request.pickupAppointmentStart() != null
                ? request.pickupAppointmentStart()
                : load.getRequestedPickupDate();
        OffsetDateTime deliveryEnd = request.deliveryAppointmentEnd() != null
                ? request.deliveryAppointmentEnd()
                : load.getRequestedDeliveryDate();
        requireWindow("pickup", pickupStart, request.pickupAppointmentEnd());
        requireWindow("delivery", request.deliveryAppointmentStart(), deliveryEnd);

        int next = stops.findByTripIdOrderByOrderAsc(trip.getId()).stream()
                        .map(TripStop::getOrder)
                        .filter(Objects::nonNull)
                        .max(Integer::compare)
                        .orElse(0)
                + 1;
        TripStop pickup = newStop(trip, load, PICKUP, next, pickupStart, request.pickupAppointmentEnd());
        copyOrigin(load, pickup);
        TripStop delivery = newStop(trip, load, DELIVERY, next + 1, request.deliveryAppointmentStart(), deliveryEnd);
        copyDestination(load, delivery);
        stops.saveAll(List.of(pickup, delivery));
        return planView(raiseVersion(trip));
    }

    @Transactional
    public TripStopPlanView detachLoad(UUID tripId, UUID loadId, Long expectedVersion) {
        Trip trip = lockEditableTrip(tripId, expectedVersion);
        List<TripStop> all = stops.findByTripIdOrderByOrderAsc(trip.getId());
        List<TripStop> ofLoad = all.stream()
                .filter(stop ->
                        stop.getLoad() != null && loadId.equals(stop.getLoad().getId()))
                .toList();
        if (ofLoad.isEmpty()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "LOAD_NOT_ON_TRIP",
                    "The load is not on this trip",
                    Map.of("loadId", loadId, "tripId", trip.getId()));
        }
        if (ofLoad.stream().anyMatch(stop -> !isPending(stop))) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "TRIP_STOP_HISTORY_PROTECTED",
                    "The load cannot be taken off the trip: one of its stops has already started",
                    Map.of("loadId", loadId, "tripId", trip.getId()));
        }
        try {
            stops.deleteAll(ofLoad);
            stops.flush();
        } catch (DataIntegrityViolationException referenced) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "TRIP_STOP_HISTORY_PROTECTED",
                    "The load cannot be taken off the trip: its stops are referenced by recorded events",
                    Map.of("loadId", loadId, "tripId", trip.getId()));
        }
        List<TripStop> remaining = new ArrayList<>(all);
        remaining.removeAll(ofLoad);
        renumber(remaining);
        return planView(raiseVersion(trip));
    }

    @Transactional
    public TripStopPlanView reorder(UUID tripId, ReorderTripStopsRequest request) {
        Trip trip = lockEditableTrip(tripId, request.expectedVersion());
        List<TripStop> current = stops.findByTripIdOrderByOrderAsc(trip.getId());
        Map<UUID, TripStop> byId = current.stream()
                .collect(Collectors.toMap(TripStop::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        List<UUID> requested = request.stopIds();
        Set<UUID> duplicates = new LinkedHashSet<>();
        Set<UUID> seen = new HashSet<>();
        for (UUID id : requested) {
            if (!seen.add(id)) {
                duplicates.add(id);
            }
        }
        Set<UUID> unknown = new LinkedHashSet<>(requested);
        unknown.removeAll(byId.keySet());
        Set<UUID> missing = new LinkedHashSet<>(byId.keySet());
        missing.removeAll(seen);
        if (!duplicates.isEmpty() || !unknown.isEmpty() || !missing.isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "STOP_ORDER_MISMATCH",
                    "stopIds must list every stop of the trip exactly once",
                    Map.of(
                            "duplicate",
                            List.copyOf(duplicates),
                            "unknown",
                            List.copyOf(unknown),
                            "missing",
                            List.copyOf(missing)));
        }

        List<UUID> started = current.stream()
                .filter(stop -> !isPending(stop))
                .map(TripStop::getId)
                .toList();
        if (!requested.subList(0, started.size()).equals(started)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "LOCKED_STOP_MOVED",
                    "Stops that have already started must stay first, in their current order",
                    Map.of("startedStopIds", started));
        }

        List<TripStop> ordered = requested.stream().map(byId::get).toList();
        Map<UUID, Integer> lastPickup = new HashMap<>();
        for (int i = 0; i < ordered.size(); i++) {
            TripStop stop = ordered.get(i);
            if (stop.getLoad() != null && PICKUP.equalsIgnoreCase(stop.getType())) {
                lastPickup.put(stop.getLoad().getId(), i);
            }
        }
        for (int i = 0; i < ordered.size(); i++) {
            TripStop stop = ordered.get(i);
            if (stop.getLoad() != null && DELIVERY.equalsIgnoreCase(stop.getType())) {
                Integer pickupAt = lastPickup.get(stop.getLoad().getId());
                if (pickupAt != null && pickupAt > i) {
                    throw new ApiException(
                            HttpStatus.UNPROCESSABLE_ENTITY,
                            "PICKUP_AFTER_DELIVERY",
                            "A load's pickup stop must come before its delivery stop",
                            Map.of("loadId", stop.getLoad().getId(), "deliveryStopId", stop.getId()));
                }
            }
        }
        renumber(ordered);
        return planView(raiseVersion(trip));
    }

    private Trip lockEditableTrip(UUID tripId, Long expectedVersion) {
        Trip trip = trips.findByIdForUpdate(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + tripId));
        if (isOneOf(trip.getStatus(), CLOSED_TRIP_STATUSES)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCode.TRIP_IMMUTABLE_STATUS.code(),
                    "A completed or cancelled trip cannot be re-planned: " + trip.getStatus(),
                    Map.of("status", trip.getStatus()));
        }
        ExpectedVersionGuard.require(expectedVersion, trip.getVersion());
        return trip;
    }

    /** Stop rows are not part of the trip row, so the trip version is raised explicitly. */
    private Trip raiseVersion(Trip trip) {
        entityManager.lock(trip, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        entityManager.flush();
        return trip;
    }

    private void renumber(List<TripStop> ordered) {
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).setOrder(i + 1);
        }
        stops.saveAll(ordered);
    }

    private TripStopPlanView planView(Trip trip) {
        List<TripStopView> views = stops.findByTripIdOrderByOrderAsc(trip.getId()).stream()
                .map(TripStopView::of)
                .toList();
        return new TripStopPlanView(trip.getId(), trip.getVersion(), views);
    }

    private static TripStop newStop(
            Trip trip, Load load, String type, int order, OffsetDateTime windowStart, OffsetDateTime windowEnd) {
        TripStop stop = new TripStop();
        stop.setTrip(trip);
        stop.setLoad(load);
        stop.setType(type);
        stop.setOrder(order);
        stop.setStatus(PENDING);
        stop.setAppointmentStart(windowStart);
        stop.setAppointmentEnd(windowEnd);
        return stop;
    }

    private static void copyOrigin(Load load, TripStop stop) {
        stop.setAddressLine1(load.getOriginAddressLine1());
        stop.setAddressLine2(load.getOriginAddressLine2());
        stop.setAddressCity(load.getOriginAddressCity());
        stop.setAddressState(load.getOriginAddressState());
        stop.setAddressZipCode(load.getOriginAddressZipCode());
        stop.setAddressCountry(load.getOriginAddressCountry());
        stop.setLocationLatitude(load.getOriginLocationLatitude());
        stop.setLocationLongitude(load.getOriginLocationLongitude());
    }

    private static void copyDestination(Load load, TripStop stop) {
        stop.setAddressLine1(load.getDestinationAddressLine1());
        stop.setAddressLine2(load.getDestinationAddressLine2());
        stop.setAddressCity(load.getDestinationAddressCity());
        stop.setAddressState(load.getDestinationAddressState());
        stop.setAddressZipCode(load.getDestinationAddressZipCode());
        stop.setAddressCountry(load.getDestinationAddressCountry());
        stop.setLocationLatitude(load.getDestinationLocationLatitude());
        stop.setLocationLongitude(load.getDestinationLocationLongitude());
    }

    /** trip_stops requires a full address and coordinates; name every missing load field at once. */
    private static void requireCompleteAddresses(Load load) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("originAddressLine1", load.getOriginAddressLine1());
        fields.put("originAddressCity", load.getOriginAddressCity());
        fields.put("originAddressState", load.getOriginAddressState());
        fields.put("originAddressZipCode", load.getOriginAddressZipCode());
        fields.put("originAddressCountry", load.getOriginAddressCountry());
        fields.put("originLocationLatitude", load.getOriginLocationLatitude());
        fields.put("originLocationLongitude", load.getOriginLocationLongitude());
        fields.put("destinationAddressLine1", load.getDestinationAddressLine1());
        fields.put("destinationAddressCity", load.getDestinationAddressCity());
        fields.put("destinationAddressState", load.getDestinationAddressState());
        fields.put("destinationAddressZipCode", load.getDestinationAddressZipCode());
        fields.put("destinationAddressCountry", load.getDestinationAddressCountry());
        fields.put("destinationLocationLatitude", load.getDestinationLocationLatitude());
        fields.put("destinationLocationLongitude", load.getDestinationLocationLongitude());
        List<String> missing = fields.entrySet().stream()
                .filter(e -> e.getValue() == null || e.getValue() instanceof String text && text.isBlank())
                .map(Map.Entry::getKey)
                .toList();
        if (!missing.isEmpty()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "LOAD_ADDRESS_INCOMPLETE",
                    "The load's origin or destination address is incomplete: " + String.join(", ", missing),
                    Map.of("missing", missing));
        }
    }

    private static void requireWindow(String stop, OffsetDateTime start, OffsetDateTime end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "APPOINTMENT_WINDOW_INVALID",
                    "The " + stop + " appointment ends before it starts",
                    Map.of("stop", stop));
        }
    }

    static boolean isPending(TripStop stop) {
        return stop.getStatus() == null || PENDING.equalsIgnoreCase(stop.getStatus());
    }

    static boolean isOneOf(String status, Set<String> values) {
        return status != null && values.contains(status.toUpperCase(Locale.ROOT));
    }
}
