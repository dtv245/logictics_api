package com.company.logicstic.dto.driverattendance;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AttendanceAdjustmentView(
        UUID id,
        UUID shiftId,
        UUID driverId,
        String driverName,
        LocalDate shiftWorkDate,
        String requestType,
        String status,
        OffsetDateTime previousCheckInAt,
        OffsetDateTime previousCheckOutAt,
        Integer previousBreakMinutes,
        OffsetDateTime requestedCheckInAt,
        OffsetDateTime requestedCheckOutAt,
        Integer requestedBreakMinutes,
        String reason,
        UUID requestedBy,
        OffsetDateTime requestedAt,
        UUID reviewedBy,
        OffsetDateTime reviewedAt,
        String reviewNote,
        OffsetDateTime createdAt
) {}
