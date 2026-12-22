package com.company.logicstic.mapper;

import com.company.logicstic.common.Texts;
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
                Texts.mask(profile.getNationalIdNumber()),
                profile.getNationalIdIssuedDate(),
                profile.getNationalIdIssuedPlace(),
                Texts.mask(profile.getPersonalTaxCode()),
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
}
