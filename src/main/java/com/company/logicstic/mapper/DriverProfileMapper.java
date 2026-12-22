package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverprofile.DriverProfileSensitiveView;
import com.company.logicstic.dto.driverprofile.DriverProfileView;
import com.company.logicstic.entity.DriverProfile;
import org.springframework.stereotype.Component;

@Component
public class DriverProfileMapper {

    public DriverProfileView toView(DriverProfile profile) {
        return new DriverProfileView(
                profile.getId(),
                profile.getEmployee().getId(),
                profile.getDateOfBirth(),
                profile.getGender(),
                profile.getNationality(),
                profile.getMaritalStatus(),
                profile.getEducationLevel(),
                mask(profile.getNationalIdNumber()),
                profile.getNationalIdIssuedDate(),
                profile.getNationalIdIssuedPlace(),
                mask(profile.getPersonalTaxCode()),
                profile.getAvatarUrl(),
                profile.getPermanentAddress(),
                profile.getTemporaryAddress(),
                profile.getHometown(),
                profile.getCreatedAt(),
                profile.getLastModifiedAt());
    }

    public DriverProfileSensitiveView toSensitiveView(DriverProfile profile) {
        var employeeId = profile.getEmployee().getId();
        return new DriverProfileSensitiveView(
                profile.getId(),
                employeeId,
                profile.getDateOfBirth(),
                profile.getGender(),
                profile.getNationality(),
                profile.getMaritalStatus(),
                profile.getEducationLevel(),
                profile.getNationalIdNumber(),
                profile.getNationalIdIssuedDate(),
                profile.getNationalIdIssuedPlace(),
                profile.getPersonalTaxCode(),
                profile.getAvatarUrl(),
                profile.getPermanentAddress(),
                profile.getTemporaryAddress(),
                profile.getHometown(),
                profile.getCreatedAt(),
                profile.getLastModifiedAt());
    }

    private static String mask(String value) {
        if (value == null || value.isBlank()) return null;
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
