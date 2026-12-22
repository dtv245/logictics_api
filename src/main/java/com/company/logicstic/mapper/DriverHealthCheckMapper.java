package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverlicense.DriverHealthCheckView;
import com.company.logicstic.entity.DriverHealthCheck;
import com.company.logicstic.service.driver.DriverExpiryStatusCalculator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DriverHealthCheckMapper {
    private final DriverExpiryStatusCalculator expiryCalculator;

    @Autowired
    public DriverHealthCheckMapper(DriverExpiryStatusCalculator expiryCalculator) {
        this.expiryCalculator = expiryCalculator;
    }

    public DriverHealthCheckMapper() {
        this(new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh"));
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
