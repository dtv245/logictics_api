package com.company.logicstic.controller;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverattendance.AttendanceAdjustmentView;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.CheckInRequest;
import com.company.logicstic.dto.driverattendance.CheckOutRequest;
import com.company.logicstic.dto.driverattendance.CreateAttendanceAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.DriverAttendanceTimelineView;
import com.company.logicstic.dto.driverattendance.StartBreakRequest;
import com.company.logicstic.service.DriverAttendanceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/driver/me/attendance")
public class DriverSelfAttendanceController {

    private final DriverAttendanceService service;

    public DriverSelfAttendanceController(DriverAttendanceService service) {
        this.service = service;
    }

    @GetMapping("/current")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> current(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.getCurrentShift(), request));
    }

    @PostMapping("/check-in")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> checkIn(
            @Valid @RequestBody(required = false) CheckInRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.checkIn(body), request));
    }

    @PostMapping("/breaks/start")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> startBreak(
            @Valid @RequestBody StartBreakRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.startBreak(body), request));
    }

    @PostMapping("/breaks/end")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> endBreak(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.endBreak(), request));
    }

    @PostMapping("/check-out")
    public ResponseEntity<ApiResponse<AttendanceShiftView>> checkOut(
            @Valid @RequestBody(required = false) CheckOutRequest body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.checkOut(body), request));
    }

    @GetMapping("/timeline")
    public ResponseEntity<ApiResponse<DriverAttendanceTimelineView>> timeline(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String timezone,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.getMyTimeline(from, to, timezone), request));
    }

    @PostMapping("/adjustments")
    public ResponseEntity<ApiResponse<AttendanceAdjustmentView>> submitAdjustment(
            @Valid @RequestBody CreateAttendanceAdjustmentRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.submitMyAdjustment(body), request));
    }

    @GetMapping("/adjustments")
    public ResponseEntity<ApiResponse<PagedResponse<AttendanceAdjustmentView>>> listAdjustments(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                service.listMyAdjustments(page, pageSize), request));
    }
}
