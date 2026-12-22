package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverprofile.DriverDependentSensitiveView;
import com.company.logicstic.dto.driverprofile.DriverDependentView;
import com.company.logicstic.entity.DriverDependent;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class DriverDependentMapper {

    public DriverDependentView toView(DriverDependent dependent) {
        UUID employeeId = dependent.getEmployee().getId();
        return new DriverDependentView(
                dependent.getId(),
                employeeId,
                dependent.getFullName(),
                dependent.getRelationship(),
                dependent.getDateOfBirth(),
                mask(dependent.getNationalIdNumber()),
                mask(dependent.getTaxCode()),
                dependent.getDeductionStartDate(),
                dependent.getDeductionEndDate(),
                dependent.isActive(),
                dependent.getCreatedAt(),
                dependent.getLastModifiedAt());
    }

    public DriverDependentSensitiveView toSensitiveView(DriverDependent dependent) {
        UUID employeeId = dependent.getEmployee().getId();
        return new DriverDependentSensitiveView(
                dependent.getId(),
                employeeId,
                dependent.getFullName(),
                dependent.getRelationship(),
                dependent.getDateOfBirth(),
                dependent.getNationalIdNumber(),
                dependent.getTaxCode(),
                dependent.getDeductionStartDate(),
                dependent.getDeductionEndDate(),
                dependent.isActive(),
                dependent.getCreatedAt(),
                dependent.getLastModifiedAt());
    }

    private static String mask(String value) {
        if (value == null || value.isBlank()) return null;
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
