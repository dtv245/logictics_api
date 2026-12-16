package com.company.logicstic.dto.driverattendance;

import jakarta.validation.constraints.Size;

public record ApproveAdjustmentRequest(
        @Size(max = 2000) String reviewNote
) {}
