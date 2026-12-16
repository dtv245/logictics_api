package com.company.logicstic.dto.driverattendance;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public record UpdateShiftRequest(
        @NotNull OffsetDateTime checkInAt,
        @NotNull OffsetDateTime checkOutAt,
        @Min(0) Integer breakMinutes,
        UUID truckId,
        UUID tripId,
        @Size(max = 255) String checkInLocation,
        @Size(max = 255) String checkOutLocation,
        @Size(max = 500) String note,
        @Size(max = 64) String timezone,
        @NotBlank @Size(max = 2000) String reason,
        @NotNull Long expectedVersion
) {}
