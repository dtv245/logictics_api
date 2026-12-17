package com.company.logicstic.dto.driverattendance;

public record AttendanceSummaryView(
        int totalShifts,
        int completedShifts,
        int activeShifts,
        long totalGrossMinutes,
        long totalBreakMinutes,
        long totalNetWorkMinutes,
        long totalRegularMinutes,
        long totalOvertimeMinutes,
        long pendingAdjustments
) {}
