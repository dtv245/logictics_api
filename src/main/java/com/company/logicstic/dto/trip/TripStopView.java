package com.company.logicstic.dto.trip;

import com.company.logicstic.entity.TripStop;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TripStopView(
        UUID id,
        UUID tripId,
        UUID loadId,
        Integer order,
        String type,
        String status,
        OffsetDateTime appointmentStart,
        OffsetDateTime appointmentEnd,
        OffsetDateTime arrivedAt,
        OffsetDateTime serviceStartedAt,
        OffsetDateTime serviceCompletedAt,
        OffsetDateTime departedAt,
        Long dwellMinutes,
        String addressLine1,
        String addressLine2,
        String addressCity,
        String addressState,
        Double latitude,
        Double longitude) {

    /** The stop as the API shows it; dwell is arrival to departure, in whole minutes. */
    public static TripStopView of(TripStop s) {
        Long dwell = s.getArrivedAt() != null && s.getDepartedAt() != null
                ? Duration.between(s.getArrivedAt(), s.getDepartedAt()).toMinutes()
                : null;
        return new TripStopView(
                s.getId(),
                s.getTrip() != null ? s.getTrip().getId() : null,
                s.getLoad() != null ? s.getLoad().getId() : null,
                s.getOrder(),
                s.getType(),
                s.getStatus(),
                s.getAppointmentStart(),
                s.getAppointmentEnd(),
                s.getArrivedAt(),
                s.getServiceStartedAt(),
                s.getServiceCompletedAt(),
                s.getDepartedAt(),
                dwell,
                s.getAddressLine1(),
                s.getAddressLine2(),
                s.getAddressCity(),
                s.getAddressState(),
                s.getLocationLatitude(),
                s.getLocationLongitude());
    }
}
