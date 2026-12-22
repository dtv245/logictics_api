package com.company.logicstic.controller.driver;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.AttendanceSummaryView;
import com.company.logicstic.dto.driverattendance.DriverAttendanceOverviewRowView;
import com.company.logicstic.dto.driverattendance.DriverAttendanceTimelineView;
import com.company.logicstic.dto.driverattendance.ManualShiftRequest;
import com.company.logicstic.dto.driverattendance.UpdateShiftRequest;
import com.company.logicstic.dto.driverattendance.VoidShiftRequest;
import com.company.logicstic.service.driver.DriverAttendanceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/drivers")
public class DriverAttendanceController {

    private final DriverAttendanceService service;

    public DriverAttendanceController(DriverAttendanceService service) {
        this.service = service;
    }

    @GetMapping("/{driverId}/attendance/timeline")
    public ResponseEntity<ApiResponse<DriverAttendanceTimelineView>> timeline(
            @PathVariable UUID driverId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String timezone,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                service.getTimeline(driverId, from, to, timezone), request));
    }

    @GetMapping("/{driverId}/attendance/summary")
    public ResponseEntity<ApiResponse<AttendanceSummaryView>> summary(
            @PathVariable UUID driverId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String timezone,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                service.getSummary(driverId, from, to, timezone), request));
    }

    @PostMapping("/{driverId}/attendance/shifts")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> createShift(
            @PathVariable UUID driverId,
            @Valid @RequestBody ManualShiftRequest body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.createManualShift(driverId, body), request));
    }

    @PutMapping("/{driverId}/attendance/shifts/{shiftId}")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> updateShift(
            @PathVariable UUID driverId,
            @PathVariable UUID shiftId,
            @Valid @RequestBody UpdateShiftRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                service.updateShift(driverId, shiftId, body), request));
    }

    @PostMapping("/{driverId}/attendance/shifts/{shiftId}/void")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> voidShift(
            @PathVariable UUID driverId,
            @PathVariable UUID shiftId,
            @Valid @RequestBody VoidShiftRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                service.voidShift(driverId, shiftId, body), request));
    }

    @GetMapping("/attendance/overview")
    public ResponseEntity<ApiResponse<PagedResponse<DriverAttendanceOverviewRowView>>> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID driverId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String timezone,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                service.getOverview(from, to, driverId, status, page, pageSize, timezone), request));
    }
}
