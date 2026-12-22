package com.company.logicstic.mapper;

import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.driverlicense.DriverLicenseSensitiveView;
import com.company.logicstic.dto.driverlicense.DriverLicenseView;
import com.company.logicstic.dto.driverprofile.ExpiryStatus;
import com.company.logicstic.entity.Document;
import com.company.logicstic.entity.DriverLicense;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class DriverLicenseMapper {
    public DriverLicenseView toView(
            DriverLicense license, ExpiryStatus expiryStatus, ExpiryStatus medicalCertificateExpiryStatus) {
        return new DriverLicenseView(
                license.getId(),
                license.getEmployee().getId(),
                Objects.requireNonNullElse(Texts.mask(license.getLicenseNumber()), "****"),
                license.getLicenseClass(),
                license.getEndorsements(),
                license.getIssuingCountry(),
                license.getIssuingRegion(),
                license.getIssuedDate(),
                license.getExpiresAt(),
                license.getMedicalCertExpiresAt(),
                license.getIssuedPlace(),
                license.getRemainingPoints() == null
                        ? null
                        : license.getRemainingPoints().intValue(),
                id(license.getDocument()),
                id(license.getFrontImageDocument()),
                id(license.getBackImageDocument()),
                "active".equalsIgnoreCase(license.getStatus()),
                license.getCreatedAt(),
                license.getLastModifiedAt(),
                expiryStatus,
                medicalCertificateExpiryStatus);
    }

    public DriverLicenseSensitiveView toSensitiveView(DriverLicense license) {
        return new DriverLicenseSensitiveView(
                license.getId(), license.getEmployee().getId(), license.getLicenseNumber());
    }

    private static UUID id(Document document) {
        return document == null ? null : document.getId();
    }
}
