package com.company.logicstic.mapper;

import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.driverprofile.DriverInsuranceSensitiveView;
import com.company.logicstic.dto.driverprofile.DriverInsuranceView;
import com.company.logicstic.dto.driverprofile.ExpiryStatus;
import com.company.logicstic.entity.DriverInsurance;
import org.springframework.stereotype.Component;

@Component
public class DriverInsuranceMapper {

    public DriverInsuranceView toView(DriverInsurance insurance, ExpiryStatus expiryStatus) {
        var employeeId = insurance.getEmployee().getId();
        return new DriverInsuranceView(
                insurance.getId(),
                employeeId,
                Texts.mask(insurance.getSocialInsuranceNumber()),
                Texts.mask(insurance.getHealthInsuranceCardNumber()),
                insurance.getRegisteredClinic(),
                insurance.getParticipationStartDate(),
                insurance.getParticipationEndDate(),
                insurance.getSocialInsuranceStatus(),
                insurance.getHealthInsuranceStatus(),
                insurance.getUnemploymentInsuranceStatus(),
                insurance.getInsuredSalary(),
                insurance.getHealthInsuranceExpiryDate(),
                insurance.getNote(),
                insurance.isActive(),
                insurance.getCreatedAt(),
                insurance.getLastModifiedAt(),
                expiryStatus);
    }

    public DriverInsuranceSensitiveView toSensitiveView(DriverInsurance insurance, ExpiryStatus expiryStatus) {
        var employeeId = insurance.getEmployee().getId();
        return new DriverInsuranceSensitiveView(
                insurance.getId(),
                employeeId,
                insurance.getSocialInsuranceNumber(),
                insurance.getHealthInsuranceCardNumber(),
                insurance.getRegisteredClinic(),
                insurance.getParticipationStartDate(),
                insurance.getParticipationEndDate(),
                insurance.getSocialInsuranceStatus(),
                insurance.getHealthInsuranceStatus(),
                insurance.getUnemploymentInsuranceStatus(),
                insurance.getInsuredSalary(),
                insurance.getHealthInsuranceExpiryDate(),
                insurance.getNote(),
                insurance.isActive(),
                insurance.getCreatedAt(),
                insurance.getLastModifiedAt(),
                expiryStatus);
    }
}
