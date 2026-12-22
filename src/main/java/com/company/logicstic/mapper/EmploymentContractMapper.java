package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverprofile.EmploymentContractView;
import com.company.logicstic.entity.EmploymentContract;
import com.company.logicstic.service.driver.DriverExpiryStatusCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmploymentContractMapper {
    private final DriverExpiryStatusCalculator expiryCalculator;

    public EmploymentContractView toView(EmploymentContract contract) {
        return new EmploymentContractView(
                contract.getId(),
                contract.getEmployee().getId(),
                contract.getContractNumber(),
                contract.getContractType(),
                contract.getSignedDate(),
                contract.getEffectiveDate(),
                contract.getExpiryDate(),
                contract.getDocument() == null ? null : contract.getDocument().getId(),
                contract.getTerminationDate(),
                contract.getTerminationReason(),
                contract.isActive(),
                contract.getCreatedAt(),
                contract.getLastModifiedAt(),
                expiryCalculator.status(contract.getExpiryDate()));
    }
}
