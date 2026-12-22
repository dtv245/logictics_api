package com.company.logicstic.dto.container;

import com.company.logicstic.entity.Container;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Read-only container projection. Field names and types mirror the frontend
 * Container contract; no terminal location is inferred when the foreign key is
 * null.
 */
public record ContainerView(
        UUID id,
        String number,
        String isoType,
        String sealNumber,
        String bookingReference,
        String billOfLadingNumber,
        boolean isLaden,
        BigDecimal grossWeight,
        String status,
        UUID currentTerminalId,
        String notes,
        OffsetDateTime loadedAt,
        OffsetDateTime deliveredAt,
        OffsetDateTime returnedAt,
        OffsetDateTime createdAt,
        String createdBy,
        OffsetDateTime lastModifiedAt,
        String lastModifiedBy) {
    public static ContainerView from(Container container) {
        if (container == null) {
            return null;
        }
        return new ContainerView(
                container.getId(),
                container.getNumber(),
                container.getIsoType(),
                container.getSealNumber(),
                container.getBookingReference(),
                container.getBillOfLadingNumber(),
                Boolean.TRUE.equals(container.getIsLaden()),
                container.getGrossWeight(),
                container.getStatus(),
                container.getCurrentTerminal() == null
                        ? null
                        : container.getCurrentTerminal().getId(),
                container.getNotes(),
                container.getLoadedAt(),
                container.getDeliveredAt(),
                container.getReturnedAt(),
                container.getCreatedAt(),
                container.getCreatedBy(),
                container.getLastModifiedAt(),
                container.getLastModifiedBy());
    }
}
