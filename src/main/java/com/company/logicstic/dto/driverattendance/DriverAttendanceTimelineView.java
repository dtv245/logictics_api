package com.company.logicstic.dto.driverattendance;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DriverAttendanceTimelineView(
        UUID driverId,
        String driverName,
        LocalDate fromDate,
        LocalDate toDate,
        String timezone,
        AttendanceShiftView activeShift,
        AttendanceSummaryView summary,
        List<AttendanceShiftView> shifts
) {}
