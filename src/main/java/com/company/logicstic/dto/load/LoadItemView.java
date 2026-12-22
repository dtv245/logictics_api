package com.company.logicstic.dto.load;

import com.company.logicstic.entity.LoadItem;
import java.util.UUID;

public record LoadItemView(
        UUID id,
        int lineNo,
        String description,
        String sku,
        int quantity,
        String unit,
        Double weightLbs,
        Double volumeCuft) {

    public static LoadItemView of(LoadItem item) {
        return new LoadItemView(
                item.getId(),
                item.getLineNo(),
                item.getDescription(),
                item.getSku(),
                item.getQuantity(),
                item.getUnit(),
                item.getWeightLbs(),
                item.getVolumeCuft());
    }
}
