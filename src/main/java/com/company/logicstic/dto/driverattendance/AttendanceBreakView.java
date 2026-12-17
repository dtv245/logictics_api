package com.company.logicstic.dto.driverattendance;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AttendanceBreakView(
        UUID id,
        String breakType,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        Integer durationMinutes,
        BigDecimal latitude,
        BigDecimal longitude,
        String note,
        boolean open
) {}
