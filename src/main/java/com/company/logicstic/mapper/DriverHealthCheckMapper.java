package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverHealthCheckView;
import com.company.logicstic.entity.DriverHealthCheck;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DriverHealthCheckMapper {
    private final com.company.logicstic.service.driver.DriverExpiryStatusCalculator expiryCalculator;

    @Autowired
    public DriverHealthCheckMapper(com.company.logicstic.service.driver.DriverExpiryStatusCalculator expiryCalculator) {
        this.expiryCalculator = expiryCalculator;
    }

    public DriverHealthCheckMapper() {
        this(new com.company.logicstic.service.driver.DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh"));
    }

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
