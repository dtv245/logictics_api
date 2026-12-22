package com.company.logicstic.dto.driverprofile;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** The details that a new and a changed accident report share. */
public interface DriverAccidentDetails {
    UUID truckId();

    UUID tripId();

    String accidentType();

    String severity();

    OffsetDateTime accidentDateTime();

    Double latitude();

    Double longitude();

    String address();

    String description();

    String weatherConditions();

    String roadConditions();

    Boolean anyInjuries();

    Integer numberOfInjuries();

    String injuryDescription();

    Boolean vehicleDamaged();

    String vehicleDamageDescription();

    BigDecimal estimatedDamageCost();

    Boolean vehicleDrivable();

    Boolean policeReportFiled();

    String policeReportNumber();

    Boolean insuranceNotified();

    OffsetDateTime insuranceNotifiedAt();

    String insuranceClaimNumber();

    UUID documentId();
}
