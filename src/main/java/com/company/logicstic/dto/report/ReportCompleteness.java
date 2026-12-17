package com.company.logicstic.dto.report;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Describes which rows and metrics a report actually used. It exists so a
 * caller can tell a real zero from a source that was not read.
 */
public record ReportCompleteness(
        Map<String, Integer> sourceRowCounts,
        List<String> unavailableMetrics,
        List<String> limitations
) {
    public ReportCompleteness {
        sourceRowCounts = sourceRowCounts == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(sourceRowCounts));
        unavailableMetrics = unavailableMetrics == null ? List.of() : List.copyOf(unavailableMetrics);
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }
}
