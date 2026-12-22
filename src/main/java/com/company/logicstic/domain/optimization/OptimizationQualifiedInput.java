package com.company.logicstic.domain.optimization;

import com.company.logicstic.domain.optimization.OptimizationEvidence.CandidateContext;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Capacity;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Input;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Kind;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Provenance;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Qualification;
import com.company.logicstic.domain.optimization.OptimizationEvidence.Source;
import com.company.logicstic.domain.optimization.OptimizationForecast.Cost;
import com.company.logicstic.exception.BadRequestException;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Append-only authoritative evidence; scope is a real candidate, not a Trip allocation heuristic. */
public final class OptimizationQualifiedInput {
    private OptimizationQualifiedInput() {}

    public record Scope(
            @NotNull UUID loadId,
            @NotNull UUID tripId,
            @NotNull UUID driverId,
            @NotNull UUID truckId) {
        public boolean matches(CandidateContext c) {
            return c != null
                    && Objects.equals(loadId, c.loadId())
                    && Objects.equals(tripId, c.tripId())
                    && Objects.equals(driverId, c.driverId())
                    && Objects.equals(truckId, c.truckId());
        }
    }

    public record Forecast(boolean accessorialApplicable, boolean permitApplicable, List<Cost> costs) {
        public Forecast {
            costs = List.copyOf(costs);
        }
    }

    public record Payload(Capacity capacity, Qualification qualification, Forecast forecast) {}

    public record Captured(
            UUID id,
            UUID policyId,
            Kind kind,
            Scope scope,
            Source source,
            String unit,
            Instant observedAt,
            Instant expiresAt,
            Long maxAgeSeconds,
            int evidenceVersion,
            UUID supersedesInputId,
            Payload payload,
            String approvalReference,
            String reasonCode,
            String reason,
            UUID capturedBy,
            Instant capturedAt,
            String normalizedInputHash) {
        public <T> Input<T> bind(T value, CandidateContext context) {
            if (!scope.matches(context)) {
                throw new BadRequestException(
                        "OPTIMIZATION_INPUT_EVIDENCE_INVALID", "Qualified input must belong to this exact candidate");
            }
            return new Input<>(
                    value,
                    new Provenance(
                            source,
                            context,
                            id.toString(),
                            Integer.toString(evidenceVersion),
                            unit,
                            observedAt,
                            expiresAt,
                            maxAgeSeconds));
        }
    }
}
