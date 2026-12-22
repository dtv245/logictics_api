package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverprofile.DriverInsuranceSensitiveView;
import com.company.logicstic.dto.driverprofile.DriverInsuranceView;
import com.company.logicstic.entity.DriverInsurance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DriverInsuranceMapper {

    private final com.company.logicstic.service.driver.DriverExpiryStatusCalculator expiryCalculator;

    @Autowired
    public DriverInsuranceMapper(com.company.logicstic.service.driver.DriverExpiryStatusCalculator expiryCalculator) {
        this.expiryCalculator = expiryCalculator;
    }

    public DriverInsuranceMapper() {
        this(new com.company.logicstic.service.driver.DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh"));
    }

    public DriverInsuranceView toView(DriverInsurance insurance) {
        var employeeId = insurance.getEmployee().getId();
        return new DriverInsuranceView(
                insurance.getId(),
                employeeId,
                mask(insurance.getSocialInsuranceNumber()),
                mask(insurance.getHealthInsuranceCardNumber()),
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
                expiryCalculator.status(insurance.getHealthInsuranceExpiryDate()));
    }

    public DriverInsuranceSensitiveView toSensitiveView(DriverInsurance insurance) {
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
                expiryCalculator.status(insurance.getHealthInsuranceExpiryDate()));
    }

    private static String mask(String value) {
        if (value == null || value.isBlank()) return null;
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
