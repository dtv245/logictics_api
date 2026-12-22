package com.company.logicstic.domain.rating;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Báo giá tạm tính (ESTIMATE) cho Load chưa lưu. Không phải snapshot đã chấp nhận:
 * hóa đơn chỉ được lập từ AcceptedRatingSnapshot qua /api/loads/{id}/rating/accept.
 */
public record RatingQuote(
        String quoteKind,
        UUID ruleId,
        int ruleVersion,
        RatingMethod method,
        BigDecimal baseRate,
        BigDecimal minimumCharge,
        BigDecimal maximumCharge,
        LocalDate pricingDate,
        Route route,
        List<RatingLine> lines,
        BigDecimal subtotal,
        String currency,
        int currencyScale,
        String taxAvailability,
        String roundingPolicyCode,
        int roundingPolicyVersion,
        Instant calculatedAt,
        String inputHash,
        String resultHash) {
    public static final String ESTIMATE = "ESTIMATE";

    public RatingQuote {
        lines = List.copyOf(lines);
    }

    /** Quãng đường đường bộ do backend tính; null khi bảng giá FLAT không cần quãng đường. */
    public record Route(String provider, BigDecimal distanceMeters, long durationSeconds, BigDecimal eligibleMiles) {}
}
