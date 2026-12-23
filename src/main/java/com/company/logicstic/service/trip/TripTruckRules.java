package com.company.logicstic.service.trip;

import com.company.logicstic.common.WeightUnits;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ErrorCode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

/** Whether a truck can take the loads of a trip. A plan is the trip's stops in driving order, with their loads. */
final class TripTruckRules {

    private static final Set<String> OUT_OF_USE = Set.of("MAINTENANCE", "OUT_OF_SERVICE");

    private TripTruckRules() {}

    static void requireCanCarry(Truck truck, List<TripStop> plan) {
        if (TripLoads.isOneOf(truck.getStatus(), OUT_OF_USE)) {
            throw refusal(
                    ErrorCode.TRUCK_UNAVAILABLE,
                    "Truck is not available: " + truck.getStatus(),
                    Map.of("truckStatus", truck.getStatus()));
        }
        boolean hazmat = plan.stream()
                .map(TripStop::getLoad)
                .anyMatch(load -> !TripLoads.isFinal(load) && Boolean.TRUE.equals(load.getIsHazmat()));
        if (hazmat && !Boolean.TRUE.equals(truck.getIsHazmatPlacarded())) {
            throw refusal(
                    ErrorCode.TRUCK_HAZMAT_INCOMPATIBLE,
                    "Hazmat cargo requires a hazmat placarded truck",
                    Map.of("isHazmat", true));
        }
        requireCapacity(truck, plan);
    }

    static void requireCapacity(Truck truck, List<TripStop> plan) {
        Integer capacity = truck.getVehicleCapacity();
        BigDecimal weight = heaviestOnBoard(plan);
        if (capacity != null && weight.compareTo(BigDecimal.valueOf(capacity)) > 0) {
            throw refusal(
                    ErrorCode.TRUCK_CAPACITY_EXCEEDED,
                    "The loads on board weigh " + weight + " kg, the truck carries " + capacity + " kg",
                    Map.of("weightKg", weight, "capacityKg", capacity));
        }
    }

    /**
     * The most the truck will have on board at once, in kilograms. Loads that follow each other do not
     * add up: the first is off before the next is on. A load without a weight counts as nothing.
     */
    static BigDecimal heaviestOnBoard(List<TripStop> plan) {
        BigDecimal onBoard = BigDecimal.ZERO;
        BigDecimal heaviest = BigDecimal.ZERO;
        for (TripStop stop : plan) {
            Load load = stop.getLoad();
            if (!TripLoads.isFinal(load) && load.getWeightLbs() != null) {
                BigDecimal weight = WeightUnits.toKilograms(load.getWeightLbs());
                if (TripStopPlanningService.PICKUP.equalsIgnoreCase(stop.getType())) {
                    onBoard = onBoard.add(weight);
                } else if (TripStopPlanningService.DELIVERY.equalsIgnoreCase(stop.getType())) {
                    onBoard = onBoard.subtract(weight).max(BigDecimal.ZERO);
                }
            }
            // What was on board before the last started stop no longer matters.
            heaviest = TripLoads.isPending(stop) ? heaviest.max(onBoard) : onBoard;
        }
        return heaviest;
    }

    private static ApiException refusal(ErrorCode code, String message, Map<String, Object> params) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code.code(), message, params);
    }
}
