package com.company.logicstic.dto.driverattendance;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AttendanceShiftView(
        UUID id,
        UUID driverId,
        LocalDate workDate,
        String status,
        String source,
        OffsetDateTime checkInAt,
        BigDecimal checkInLatitude,
        BigDecimal checkInLongitude,
        String checkInLocation,
        String checkInNote,
        OffsetDateTime checkOutAt,
        BigDecimal checkOutLatitude,
        BigDecimal checkOutLongitude,
        String checkOutLocation,
        String checkOutNote,
        UUID truckId,
        String truckNumber,
        UUID tripId,
        Integer grossMinutes,
        Integer breakMinutes,
        Integer netWorkMinutes,
        Integer regularMinutes,
        Integer overtimeMinutes,
        Integer standardShiftMinutes,
        Integer elapsedMinutes,
        @JsonProperty("isAdjusted") boolean isAdjusted,
        Long version,
        List<AttendanceBreakView> breaks,
        List<AttendanceAdjustmentView> adjustments
) {}
