package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverCertificationView;
import com.company.logicstic.entity.DriverCertification;
import com.company.logicstic.service.driver.DriverExpiryStatusCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DriverCertificationMapper {
    private final DriverExpiryStatusCalculator expiryCalculator;

    public DriverCertificationView toView(DriverCertification certification) {
        return new DriverCertificationView(
                certification.getId(),
                certification.getEmployee().getId(),
                certification.getType(),
                certification.getName(),
                certification.getIssuedDate(),
                certification.getExpiryDate(),
                certification.getIssuer(),
                certification.getDocument() == null
                        ? null
                        : certification.getDocument().getId(),
                "active".equalsIgnoreCase(certification.getStatus()),
                certification.getCreatedAt(),
                certification.getLastModifiedAt(),
                expiryCalculator.status(certification.getExpiryDate()));
    }
}
