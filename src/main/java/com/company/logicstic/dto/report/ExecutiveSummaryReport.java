package com.company.logicstic.dto.report;

import com.company.logicstic.common.MetricDto;
import java.time.OffsetDateTime;

/**
 * Company-level KPIs computed from the current tables. Metrics whose source is
 * absent are returned as {@code UNAVAILABLE} with an explicit reason; they are
 * never replaced with zero or a derived guess.
 */
public record ExecutiveSummaryReport(
        ReportPeriodDto period,
        OffsetDateTime generatedAt,
        MetricDto fleetSize,
        MetricDto activeCustomers,
        MetricDto onTimeDeliveryPct,
        MetricDto trucksWithLoadsPct,
        MetricDto loadedMilesPct,
        MetricDto fleetUtilizationPct,
        MetricDto difotPct,
        ReportCompleteness completeness
) {}
