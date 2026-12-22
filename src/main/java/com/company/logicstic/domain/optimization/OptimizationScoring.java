package com.company.logicstic.domain.optimization;

import com.company.logicstic.domain.optimization.OptimizationScoringPolicy.Utility;
import com.company.logicstic.exception.BadRequestException;
import java.math.BigDecimal;
import java.util.Map;

/** Score of one candidate with every component that explains it. */
public final class OptimizationScoring {
    private OptimizationScoring() {}

    public record ComponentResult(
            BigDecimal rawValue,
            String rawUnit,
            BigDecimal normalizedUtility,
            BigDecimal weight,
            BigDecimal contribution) {}

    public record Score(
            OptimizationScoringPolicy policy, Map<Utility, ComponentResult> components, BigDecimal finalScore) {
        public Score {
            if (policy == null
                    || components == null
                    || components.size() != Utility.values().length
                    || finalScore == null) {
                throw invalid("Complete explicit score explanation required");
            }
            BigDecimal sum = BigDecimal.ZERO;
            for (Utility utility : Utility.values()) {
                ComponentResult component = components.get(utility);
                if (component == null
                        || component.rawValue() == null
                        || component.rawUnit() == null
                        || component.normalizedUtility() == null
                        || component.weight() == null
                        || component.contribution() == null
                        || component.normalizedUtility().signum() < 0
                        || component.normalizedUtility().compareTo(BigDecimal.ONE) > 0
                        || component.normalizedUtility().scale()
                                != policy.numeric().utilityScale()
                        || component.weight().scale() != policy.numeric().weightScale()
                        || component.weight().compareTo(policy.weights().get(utility)) != 0
                        || component.contribution().scale() != policy.numeric().contributionScale()
                        || component
                                        .contribution()
                                        .compareTo(policy.numeric()
                                                .contribution(component
                                                        .normalizedUtility()
                                                        .multiply(
                                                                component.weight(),
                                                                policy.numeric().context())))
                                != 0) {
                    throw invalid("Stored component precision/weight/contribution is inconsistent");
                }
                sum = sum.add(component.contribution());
            }
            if (finalScore.scale() != policy.numeric().scoreScale() || finalScore.compareTo(sum) != 0) {
                throw invalid("Final score must equal stored contributions exactly");
            }
            components = Map.copyOf(components);
        }
    }

    private static BadRequestException invalid(String message) {
        return new BadRequestException("OPTIMIZATION_SCORE_INVALID", message);
    }
}
