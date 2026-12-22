package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverHealthCheckView;
import com.company.logicstic.entity.DriverHealthCheck;
import com.company.logicstic.service.driver.DriverExpiryStatusCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DriverHealthCheckMapper {
    private final DriverExpiryStatusCalculator expiryCalculator;

    public DriverHealthCheckView toView(DriverHealthCheck check) {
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
                expiryCalculator.status(check.getExpiryDate()));
    }
}
