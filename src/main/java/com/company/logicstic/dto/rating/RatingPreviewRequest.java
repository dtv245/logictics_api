package com.company.logicstic.dto.rating;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Explicit accounting request dimensions; customer/date always come from persisted Load. */
public record RatingPreviewRequest(
        UUID contractId,
        @Positive Integer contractVersion,
        String lane,
        String equipment,
        String service,
        String tier,
        @NotBlank String currency,

        @NotBlank @Size(max = 2000) String contextSource,

        UUID linehaulMileageEvidenceId,
        UUID fscMileageEvidenceId,
        @NotNull List<@NotNull UUID> accessorialIds) {
    public RatingPreviewRequest {
        if (accessorialIds != null) {
            accessorialIds = Collections.unmodifiableList(new ArrayList<>(accessorialIds));
        }
    }
}
