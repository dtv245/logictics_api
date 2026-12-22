package com.company.logicstic.dto.load;

import com.company.logicstic.entity.LoadException;
import java.time.OffsetDateTime;
import java.util.UUID;

/** An incident on a load (delay, damage, ...); open until resolved. */
public record LoadExceptionView(
        UUID id,
        UUID loadId,
        String type,
        String reason,
        OffsetDateTime occurredAt,
        boolean resolved,
        OffsetDateTime resolvedAt,
        String resolution,
        UUID reportedById,
        String reportedByName,
        OffsetDateTime createdAt) {

    public static LoadExceptionView of(LoadException e) {
        return new LoadExceptionView(
                e.getId(),
                e.getLoad() != null ? e.getLoad().getId() : null,
                e.getType(),
                e.getReason(),
                e.getOccurredAt(),
                e.getResolvedAt() != null,
                e.getResolvedAt(),
                e.getResolution(),
                e.getReportedById(),
                e.getReportedByName(),
                e.getCreatedAt());
    }
}
