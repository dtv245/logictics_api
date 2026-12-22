package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverHealthCheckView;
import com.company.logicstic.dto.driverprofile.ExpiryStatus;
import com.company.logicstic.entity.DriverHealthCheck;
import org.springframework.stereotype.Component;

@Component
public class DriverHealthCheckMapper {
    public DriverHealthCheckView toView(DriverHealthCheck check, ExpiryStatus expiryStatus) {
        var employeeId = check.getEmployee().getId();
        return new DriverHealthCheckView(
                check.getId(),
                employeeId,
                check.getCheckedDate(),
                check.getExpiryDate(),
                check.getFacility(),
                check.getConclusion(),
                check.getDocument() == null ? null : check.getDocument().getId(),
                "active".equalsIgnoreCase(check.getStatus()),
                check.getCreatedAt(),
                check.getLastModifiedAt(),
                expiryStatus);
    }
}
