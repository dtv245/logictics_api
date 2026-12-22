package com.company.logicstic.service.optimization;

import com.company.logicstic.domain.optimization.OptimizationScoringPolicy;
import com.company.logicstic.domain.optimization.OptimizationScoringPolicy.Knot;
import com.company.logicstic.domain.optimization.OptimizationScoringPolicy.NumericPolicy;
import com.company.logicstic.domain.optimization.OptimizationScoringPolicy.PolicyReference;
import com.company.logicstic.domain.optimization.OptimizationScoringPolicy.Utility;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The scoring contract confirmed in OPT-DEC-006/007/008, as a client publishes it. */
public final class ApprovedScoringPolicy {
    private ApprovedScoringPolicy() {}

    public static OptimizationScoringPolicy v1() {
        return new OptimizationScoringPolicy(
                new PolicyReference("OPT_UTILITY_V1", 1),
                new PolicyReference("OPT_WEIGHT_V1", 1),
                new PolicyReference("OPT_NUMERIC_V1", 1),
                Map.of(
                        Utility.DEADHEAD,
                        curve("0", "1", "0.10", "0.90", "0.25", "0.70", "0.50", "0.40", "1", "0"),
                        Utility.MARGIN,
                        curve("0", "0", "0.05", "0.25", "0.10", "0.50", "0.20", "0.80", "0.30", "1"),
                        Utility.ON_TIME,
                        curve("0", "0", "30", "0.25", "60", "0.50", "120", "0.80", "180", "1"),
                        Utility.HOS,
                        curve("0", "0", "0.05", "0.25", "0.10", "0.50", "0.20", "0.80", "0.30", "1")),
                Map.of(
                        Utility.DEADHEAD,
                        new BigDecimal("0.25"),
                        Utility.MARGIN,
                        new BigDecimal("0.35"),
                        Utility.ON_TIME,
                        new BigDecimal("0.30"),
                        Utility.HOS,
                        new BigDecimal("0.10")),
                new NumericPolicy(34, RoundingMode.HALF_EVEN, 6, 6, 8, 8));
    }

    /** Pairs of raw value and utility. */
    private static List<Knot> curve(String... pairs) {
        List<Knot> knots = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2)
            knots.add(new Knot(new BigDecimal(pairs[i]), new BigDecimal(pairs[i + 1])));
        return knots;
    }
}
