package com.company.logicstic.domain.optimization;

import com.company.logicstic.domain.optimization.OptimizationEvidence.Input;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Approved cost estimates and accepted revenue behind the expected margin of one candidate. */
public final class OptimizationForecast {
    private OptimizationForecast() {}

    public enum Category {
        FUEL,
        DRIVER,
        TOLL,
        ACCESSORIAL,
        PERMIT
    }

    public record Revenue(UUID ratingSnapshotId, UUID loadId, String currency, BigDecimal acceptedSubtotalBeforeTax) {}

    public record ZeroCostEvidence(String reasonCode, String reason, UUID confirmedBy, Instant confirmedAt) {}

    public record Cost(
            UUID costId,
            long ledgerVersion,
            Category category,
            String costBasis,
            String status,
            String currency,
            BigDecimal amount,
            UUID approvedBy,
            Instant approvedAt,
            String forecastPolicyCode,
            int forecastPolicyVersion,
            ZeroCostEvidence zeroEvidence) {}

    public record Result(
            UUID ratingSnapshotId,
            List<UUID> forecastCostIds,
            Set<Category> requiredCategories,
            List<Input<Cost>> costEvidence,
            String currency,
            BigDecimal expectedRevenue,
            BigDecimal expectedVariableCost,
            BigDecimal expectedContributionMargin) {
        public Result {
            forecastCostIds = List.copyOf(forecastCostIds);
            requiredCategories = Set.copyOf(requiredCategories);
            costEvidence = List.copyOf(costEvidence);
        }
    }
}
