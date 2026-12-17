package com.company.logicstic.dto.routing;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;

/**
 * Optional planning inputs for a read-only route preview.
 *
 * @param objective             travel-time or road-distance objective; defaults to {@code MIN_DURATION}
 * @param departureAt           planning clock; defaults to the server time. A value is required to
 *                              reproduce a preview deterministically.
 * @param serviceMinutesPerStop uniform service time applied to every planned stop; defaults to 0
 *                              because no per-stop service-time field exists in the current model
 * @param respectTimeWindows    enforce {@code appointmentStart}/{@code appointmentEnd}; defaults to true
 */
public record RoutePreviewRequest(
        RouteObjective objective,
        OffsetDateTime departureAt,
        @Min(0) @Max(240) Integer serviceMinutesPerStop,
        Boolean respectTimeWindows) {
}
