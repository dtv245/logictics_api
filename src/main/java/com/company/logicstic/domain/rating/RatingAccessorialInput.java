package com.company.logicstic.domain.rating;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record RatingAccessorialInput(
        UUID chargeId,
        UUID loadId,
        String type,
        String status,
        BigDecimal quantity,
        String unit,
        BigDecimal rate,
        BigDecimal customerAmount,
        String currency,
        UUID approvedBy,
        OffsetDateTime approvedAt,
        Long sourceVersion) {}
