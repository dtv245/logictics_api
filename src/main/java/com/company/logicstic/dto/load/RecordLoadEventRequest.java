package com.company.logicstic.dto.load;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RecordLoadEventRequest(
        @NotBlank @Size(max = 60) String eventType,
        @Size(max = 40) String previousStatus,
        @Size(max = 40) String newStatus,
        OffsetDateTime occurredAt,
        Double latitude,
        Double longitude,
        @Size(max = 30) String source,
        UUID actorId,
        UUID tripId,
        UUID tripStopId,
        UUID documentId,
        @Size(max = 2000) String note
) {}
