package com.company.logicstic.dto.driverattendance;

import java.time.OffsetDateTime;
import java.util.UUID;

public record DriverAttendanceOverviewRowView(
        UUID driverId,
        String driverName,
        int totalShifts,
        int completedShifts,
        int activeShifts,
        long totalGrossMinutes,
        long totalBreakMinutes,
        long totalNetWorkMinutes,
        long totalRegularMinutes,
        long totalOvertimeMinutes,
        String activeShiftStatus,
        OffsetDateTime activeShiftCheckInAt,
        long pendingAdjustments
) {}
