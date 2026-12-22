package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverCertificationView;
import com.company.logicstic.dto.driverprofile.ExpiryStatus;
import com.company.logicstic.entity.DriverCertification;
import org.springframework.stereotype.Component;

@Component
public class DriverCertificationMapper {
    public DriverCertificationView toView(DriverCertification certification, ExpiryStatus expiryStatus) {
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
                expiryStatus);
    }
}
