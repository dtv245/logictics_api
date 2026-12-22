package com.company.logicstic.dto.load;

import java.util.List;
import java.util.UUID;

/**
 * Cargo lines of a load with their sums. Totals are null when no line carries that measure;
 * {@code loadWeightLbs}/{@code loadVolumeCuft} are the load's own figures used for pricing.
 */
public record LoadItemsView(
        UUID loadId,
        List<LoadItemView> items,
        Double totalWeightLbs,
        Double totalVolumeCuft,
        Double loadWeightLbs,
        Double loadVolumeCuft) {

    public LoadItemsView {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
