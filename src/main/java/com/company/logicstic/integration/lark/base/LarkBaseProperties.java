package com.company.logicstic.integration.lark.base;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.lark.base")
@Validated
public record LarkBaseProperties(
        boolean enabled,
        @NotNull String appToken,
        @NotNull String loadsTableId,
        @NotNull String driversTableId,
        /**
         * Field ids (the "fld..." ids Lark sends in record-changed events, not field names) of loads-table
         * columns written only by the AI. An event that changes nothing but these fields is ignored, so the
         * AI's own writes do not trigger another evaluation. Empty while the AI writes nothing to Lark Base.
         */
        List<String> aiOwnedFieldIds) {

    public LarkBaseProperties {
        aiOwnedFieldIds = aiOwnedFieldIds == null
                ? List.of()
                : aiOwnedFieldIds.stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(id -> !id.isEmpty())
                        .toList();
        if (appToken == null) {
            appToken = "";
        }
        if (loadsTableId == null) {
            loadsTableId = "";
        }
        if (driversTableId == null) {
            driversTableId = "";
        }
    }
}
