package com.company.logicstic.dto.driverattendance;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CreateAttendanceAdjustmentRequest(
        UUID shiftId,
        @NotBlank @Pattern(regexp = "(?i)EDIT_TIME|MANUAL_SHIFT|VOID_SHIFT") String requestType,
        OffsetDateTime requestedCheckInAt,
        OffsetDateTime requestedCheckOutAt,
        @Min(0) Integer requestedBreakMinutes,
        @NotBlank @Size(max = 2000) String reason
) {}
