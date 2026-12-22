package com.company.logicstic.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.dto.driverlicense.CreateDriverCertificationRequest;
import com.company.logicstic.dto.driverlicense.CreateDriverHealthCheckRequest;
import com.company.logicstic.dto.driverlicense.CreateDriverLicenseRequest;
import com.company.logicstic.dto.driverprofile.CreateDriverEmergencyContactRequest;
import com.company.logicstic.dto.driverprofile.UpsertDriverProfileRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DriverProfileRequestValidationTest {
    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void profileRejectsFutureBirthDateAndUnknownEnumValues() {
        var valid = new UpsertDriverProfileRequest(
                LocalDate.now().minusYears(30),
                "UNSPECIFIED",
                null,
                "OTHER",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        assertValid(valid);

        var invalid = new UpsertDriverProfileRequest(
                LocalDate.now().plusDays(1),
                "UNKNOWN",
                null,
                "UNKNOWN",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        assertViolation(invalid, "dateOfBirth");
        assertViolation(invalid, "gender");
        assertViolation(invalid, "maritalStatus");
    }

    @Test
    void emergencyContactChecksRequiredTextPhonePatternAndDatabaseLengths() {
        var valid = new CreateDriverEmergencyContactRequest(
                "Contact", "Sibling", "+1 (555) 123-4567", "x".repeat(1000), true);
        assertValid(valid);
        assertViolation(new CreateDriverEmergencyContactRequest(" ", "Sibling", "not a phone", null, true), "fullName");
        assertViolation(
                new CreateDriverEmergencyContactRequest("Contact", "Sibling", "not a phone", null, true),
                "phoneNumber");
        assertViolation(
                new CreateDriverEmergencyContactRequest("Contact", "Sibling", "+15551234567", "x".repeat(1001), true),
                "address");
    }

    @Test
    void licenseDatesAndPointsHonorFieldConstraintsWhileCrossDateOrderStaysInService() {
        var valid = new CreateDriverLicenseRequest(
                "DL123",
                "C",
                null,
                "VN",
                "HCM",
                OffsetDateTime.now().minusYears(1),
                OffsetDateTime.now().plusYears(1),
                null,
                12,
                null,
                UUID.randomUUID(),
                null,
                null);
        assertValid(valid);
        assertViolation(
                new CreateDriverLicenseRequest(
                        "DL123",
                        "C",
                        null,
                        "VN",
                        "HCM",
                        OffsetDateTime.now().plusDays(1),
                        OffsetDateTime.now().plusYears(1),
                        null,
                        12,
                        null,
                        null,
                        null,
                        null),
                "issuedDate");
        assertViolation(
                new CreateDriverLicenseRequest(
                        "DL123",
                        "C",
                        null,
                        "VN",
                        "HCM",
                        OffsetDateTime.now().minusYears(1),
                        OffsetDateTime.now().plusYears(1),
                        null,
                        13,
                        null,
                        null,
                        null,
                        null),
                "remainingPoints");
    }

    @Test
    void healthAndCertificationRequestsRejectFutureIssuesAndUnsupportedEnums() {
        assertValid(new CreateDriverHealthCheckRequest(
                LocalDate.now(), LocalDate.now().plusDays(1), "Clinic", "FIT", null));
        assertViolation(
                new CreateDriverHealthCheckRequest(
                        LocalDate.now().plusDays(1), LocalDate.now().plusDays(2), "Clinic", "FIT", null),
                "checkedDate");
        assertViolation(
                new CreateDriverHealthCheckRequest(
                        LocalDate.now(), LocalDate.now().plusDays(1), "Clinic", "PENDING", null),
                "conclusion");

        assertValid(new CreateDriverCertificationRequest("SAFETY", "Safety", LocalDate.now(), null, null, null));
        assertViolation(
                new CreateDriverCertificationRequest("UNKNOWN", "Safety", LocalDate.now(), null, null, null), "type");
        assertViolation(
                new CreateDriverCertificationRequest(
                        "SAFETY", "Safety", LocalDate.now().plusDays(1), null, null, null),
                "issuedDate");
    }

    private static void assertValid(Object request) {
        assertTrue(
                validator.validate(request).isEmpty(), () -> "Unexpected violations: " + validator.validate(request));
    }

    private static void assertViolation(Object request, String field) {
        assertFalse(
                validator.validate(request).stream()
                        .noneMatch(violation ->
                                violation.getPropertyPath().toString().equals(field)),
                () -> "Expected a violation for " + field + ", got " + validator.validate(request));
    }
}
