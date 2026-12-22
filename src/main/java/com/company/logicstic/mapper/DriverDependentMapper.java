package com.company.logicstic.mapper;

import com.company.logicstic.common.Texts;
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
                Texts.mask(dependent.getNationalIdNumber()),
                Texts.mask(dependent.getTaxCode()),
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
}
