package com.company.logicstic.controller.trip;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.trip.AttachLoadToTripRequest;
import com.company.logicstic.dto.trip.ReorderTripStopsRequest;
import com.company.logicstic.dto.trip.TripEtaView;
import com.company.logicstic.dto.trip.TripStopPlanView;
import com.company.logicstic.service.routing.TripEtaService;
import com.company.logicstic.service.trip.TripStopPlanningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Builds a trip's stop plan and estimates its arrivals. */
@RestController
@RequestMapping("/api/trips/{tripId}")
@RequiredArgsConstructor
public class TripPlanningController {

    private final TripStopPlanningService planning;
    private final TripEtaService etas;

    @Operation(
            summary = "Put a load on the trip",
            description = "Appends a PICKUP stop (load origin) and a DELIVERY stop (load destination).")
    @PostMapping("/loads")
    public ResponseEntity<ApiResponse<TripStopPlanView>> attachLoad(
            @PathVariable UUID tripId, @Valid @RequestBody AttachLoadToTripRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(planning.attachLoad(tripId, body), request));
    }

    @Operation(summary = "Take a load off the trip", description = "Only while all of the load's stops are PENDING.")
    @DeleteMapping("/loads/{loadId}")
    public ResponseEntity<ApiResponse<TripStopPlanView>> detachLoad(
            @PathVariable UUID tripId,
            @PathVariable UUID loadId,
            @Parameter(description = "The trip version the caller read") @RequestParam Long expectedVersion,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(planning.detachLoad(tripId, loadId, expectedVersion), request));
    }

    @Operation(
            summary = "Save the stop order",
            description = "Send every stop id in the new order; a route-preview proposedOrder can be applied as is.")
    @PutMapping("/stops/order")
    public ResponseEntity<ApiResponse<TripStopPlanView>> reorder(
            @PathVariable UUID tripId, @Valid @RequestBody ReorderTripStopsRequest body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(planning.reorder(tripId, body), request));
    }

    @Operation(summary = "ETA of every stop in the saved order")
    @GetMapping("/eta")
    public ResponseEntity<ApiResponse<TripEtaView>> eta(
            @PathVariable UUID tripId,
            @Parameter(description = "Service minutes at each stop, 0-240 (default 0)") @RequestParam(required = false)
                    Integer serviceMinutesPerStop,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(etas.tripEta(tripId, serviceMinutesPerStop), request));
    }
}
