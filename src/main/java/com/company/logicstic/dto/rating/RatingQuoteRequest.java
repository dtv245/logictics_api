package com.company.logicstic.dto.rating;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Báo giá tạm tính cho Load CHƯA lưu. Không nhận khoảng cách hay số tiền từ client:
 * quãng đường do backend tự tính qua RoadRoutingProvider, giá do RateRuleResolver + RatingEngine.
 * pickupDate là ngày nghiệp vụ người dùng chọn, dùng làm pricingDate để khớp hiệu lực bảng giá.
 */
public record RatingQuoteRequest(
        @NotNull UUID customerId,
        @NotNull LocalDate pickupDate,
        @NotBlank @Size(max = 3) String currency,
        UUID contractId,
        @Positive Integer contractVersion,
        @Size(max = 120) String lane,
        @Size(max = 120) String equipment,
        @Size(max = 120) String service,
        @Size(max = 120) String tier,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double originLatitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double originLongitude,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double destinationLatitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double destinationLongitude
) { }
