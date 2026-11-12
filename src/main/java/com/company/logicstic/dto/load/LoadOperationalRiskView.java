package com.company.logicstic.dto.load;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Current, explainable risk facts for one load; this is not a predictive score. */
public record LoadOperationalRiskView(
        LoadView load,
        boolean unassignedTruck,
        List<RiskReason> riskReasons
) {
    public LoadOperationalRiskView {
        riskReasons = List.copyOf(riskReasons);
    }

    public record RiskReason(
            String code,
            String message,
            UUID exceptionId,
            String exceptionType,
            String exceptionReason,
            OffsetDateTime detectedAt,
            OffsetDateTime dueAt
    ) { }
}
