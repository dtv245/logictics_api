package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverLicenseSensitiveView;
import com.company.logicstic.dto.driverlicense.DriverLicenseView;
import com.company.logicstic.entity.DriverLicense;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DriverLicenseMapper {
    private final com.company.logicstic.service.driver.DriverExpiryStatusCalculator expiryCalculator;

    @Autowired
    public DriverLicenseMapper(com.company.logicstic.service.driver.DriverExpiryStatusCalculator expiryCalculator) {
        this.expiryCalculator = expiryCalculator;
    }

    public DriverLicenseMapper() {
        this(new com.company.logicstic.service.driver.DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh"));
    }

    public DriverLicenseView toView(DriverLicense license) {
        return new DriverLicenseView(
                license.getId(),
                license.getEmployee().getId(),
                mask(license.getLicenseNumber()),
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
                expiryCalculator.status(license.getExpiresAt()),
                expiryCalculator.status(license.getMedicalCertExpiresAt()));
    }

    public DriverLicenseSensitiveView toSensitiveView(DriverLicense license) {
        return new DriverLicenseSensitiveView(
                license.getId(), license.getEmployee().getId(), license.getLicenseNumber());
    }

    private static java.util.UUID id(com.company.logicstic.entity.Document document) {
        return document == null ? null : document.getId();
    }

    private static String mask(String value) {
        if (value == null || value.isBlank()) return "****";
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
