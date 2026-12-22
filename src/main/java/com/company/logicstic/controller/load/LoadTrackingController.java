package com.company.logicstic.controller.load;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.load.CreateLoadExceptionRequest;
import com.company.logicstic.dto.load.LoadEtaView;
import com.company.logicstic.dto.load.LoadExceptionView;
import com.company.logicstic.dto.load.ResolveLoadExceptionRequest;
import com.company.logicstic.service.load.LoadExceptionService;
import com.company.logicstic.service.routing.TripEtaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A load's ETA and its exceptions (incidents). */
@RestController
@RequestMapping("/api/loads/{loadId}")
@RequiredArgsConstructor
public class LoadTrackingController {

    private final TripEtaService etas;
    private final LoadExceptionService exceptions;

    @Operation(
            summary = "Pickup and delivery ETA of the load",
            description =
                    "available=false with unavailableReason when the load is on no trip or routing is unavailable.")
    @GetMapping("/eta")
    public ResponseEntity<ApiResponse<LoadEtaView>> eta(
            @PathVariable UUID loadId,
            @Parameter(description = "Service minutes at each stop, 0-240 (default 0)") @RequestParam(required = false)
                    Integer serviceMinutesPerStop,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(etas.loadEta(loadId, serviceMinutesPerStop), request));
    }

    @Operation(summary = "List the load's exceptions, newest first")
    @GetMapping("/exceptions")
    public ResponseEntity<ApiResponse<List<LoadExceptionView>>> list(
            @PathVariable UUID loadId,
            @Parameter(description = "OPEN or RESOLVED; all when omitted") @RequestParam(required = false)
                    String status,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(exceptions.list(loadId, status), request));
    }

    @Operation(summary = "Report an exception on the load")
    @PostMapping("/exceptions")
    public ResponseEntity<ApiResponse<LoadExceptionView>> report(
            @PathVariable UUID loadId,
            @Valid @RequestBody CreateLoadExceptionRequest body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(exceptions.report(loadId, body), request));
    }

    @Operation(summary = "Resolve an exception")
    @PostMapping("/exceptions/{exceptionId}/resolve")
    public ResponseEntity<ApiResponse<LoadExceptionView>> resolve(
            @PathVariable UUID loadId,
            @PathVariable UUID exceptionId,
            @Valid @RequestBody ResolveLoadExceptionRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(exceptions.resolve(loadId, exceptionId, body), request));
    }
}
