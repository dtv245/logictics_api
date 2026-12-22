package com.company.logicstic.domain.optimization;

import com.company.logicstic.domain.optimization.OptimizationEvidence.Assessment;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Bundle;
import com.company.logicstic.domain.optimization.OptimizationEvidence.CandidateContext;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Facts;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Input;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Policy;
import com.company.logicstic.domain.optimization.OptimizationForecast.Result;
import com.company.logicstic.domain.optimization.OptimizationQualifiedInput.Scope;
import com.company.logicstic.domain.optimization.OptimizationScoring.Score;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OptimizationAudit {
    private OptimizationAudit() {}

    public record PublishedPolicy(
            UUID id,
            String code,
            int version,
            Policy eligibilitySourcePolicy,
            OptimizationScoringPolicy scoringPolicy,
            String approvalReference,
            UUID publishedBy,
            Instant publishedAt) {}

    public record Target(
            @NotNull UUID loadId,
            @NotNull UUID tripId,
            @NotNull UUID ratingSnapshotId,
            @NotNull UUID pickupStopId) {
        /** Historical audit deserialization/fixtures only; new commands require an explicit pickup stop. */
        public Target(UUID loadId, UUID tripId, UUID ratingSnapshotId) {
            this(loadId, tripId, ratingSnapshotId, null);
        }
    }

    public record SourceSelection(
            @NotNull @Valid Scope scope,

            @NotNull UUID capacityInputId,
            @NotNull UUID qualificationInputId,
            @NotNull UUID forecastInputId) {}

    public record RunRequest(
            String idempotencyKey,
            UUID policyId,
            List<Target> targets,
            List<UUID> driverIds,
            List<UUID> truckIds,
            List<SourceSelection> sourceSelections,
            String tenantScope) {
        public RunRequest {
            targets = targets == null ? null : List.copyOf(targets);
            driverIds = driverIds == null ? null : List.copyOf(driverIds);
            truckIds = truckIds == null ? null : List.copyOf(truckIds);
            sourceSelections = sourceSelections == null ? null : List.copyOf(sourceSelections);
        }

        public RunRequest(String key, UUID policyId, List<Target> targets, List<UUID> drivers, List<UUID> trucks) {
            this(key, policyId, targets, drivers, trucks, null, null);
        }
    }

    public record PolicySnapshot(Policy eligibilitySourcePolicy, OptimizationScoringPolicy scoringPolicy) {}

    public record Run(
            UUID id,
            UUID policyId,
            Instant createdAt,
            Instant planningUntil,
            UUID createdBy,
            String idempotencyKey,
            String normalizedInputHash,
            RunRequest requestSnapshot,
            PolicySnapshot policySnapshot,
            Instant calculatedAt,
            long durationMillis,
            String correlationId) {}

    public record Explanation(
            CandidateContext context,
            Facts facts,
            Bundle evidence,
            Input<Assessment> hos,
            Result forecast,
            boolean feasible,
            List<String> rejectionCodes,
            Score score,
            String databaseStateFingerprint) {
        public Explanation {
            rejectionCodes = List.copyOf(rejectionCodes);
        }

        public Explanation(
                CandidateContext context,
                Facts facts,
                Bundle evidence,
                Input<Assessment> hos,
                Result forecast,
                boolean feasible,
                List<String> rejectionCodes,
                Score score) {
            this(context, facts, evidence, hos, forecast, feasible, rejectionCodes, score, null);
        }
    }

    public record Candidate(
            UUID id,
            UUID runId,
            UUID loadId,
            UUID tripId,
            UUID driverId,
            UUID truckId,
            UUID ratingSnapshotId,
            boolean feasible,
            List<String> rejectionCodes,
            BigDecimal finalScore,
            Integer rank,
            String inputFingerprint,
            Explanation explanation) {
        public Candidate {
            rejectionCodes = List.copyOf(rejectionCodes);
        }
    }

    /** A dispatcher's acceptance of one candidate, with the evidence checked again at that moment. */
    public record Accepted(
            UUID id,
            UUID runId,
            UUID candidateId,
            UUID loadId,
            UUID tripId,
            UUID driverId,
            UUID truckId,
            UUID driverAssignmentId,
            String originalInputFingerprint,
            Explanation revalidationSnapshot,
            UUID acceptedBy,
            Instant acceptedAt) {}

    public record Outcome(Run run, List<Candidate> candidates) {
        public Outcome {
            candidates = List.copyOf(candidates);
        }
    }
}
