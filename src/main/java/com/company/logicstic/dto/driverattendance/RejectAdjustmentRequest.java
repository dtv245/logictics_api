package com.company.logicstic.dto.driverattendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectAdjustmentRequest(
        @NotBlank @Size(max = 2000) String reviewNote
) {}
