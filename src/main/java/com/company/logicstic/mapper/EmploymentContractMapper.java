package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverprofile.EmploymentContractView;
import com.company.logicstic.dto.driverprofile.ExpiryStatus;
import com.company.logicstic.entity.EmploymentContract;
import org.springframework.stereotype.Component;

@Component
public class EmploymentContractMapper {
    public EmploymentContractView toView(EmploymentContract contract, ExpiryStatus expiryStatus) {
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
                expiryStatus);
    }
}
