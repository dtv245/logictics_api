package com.company.logicstic.dto.report;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record DriverRankingReport(
        ReportPeriodDto period,
        String currency,
        String sortBy,
        List<DriverRankingItem> drivers,
        DriverRankingWeights weights,
        @JsonProperty("isMock") boolean isMock) {}
