package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.DriverIdentifierFingerprint;
import com.company.logicstic.dto.driverlicense.CreateDriverLicenseRequest;
import com.company.logicstic.entity.DriverLicense;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.DriverLicenseMapper;
import com.company.logicstic.repository.DocumentRepository;
import com.company.logicstic.repository.DriverLicenseRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverLicenseServiceTest {
    private final UUID driverId = UUID.randomUUID();
    private DriverLicenseRepository licenses;
    private EmployeeRepository employees;
    private DriverLicenseService service;

    @BeforeEach
    void setUp() {
        licenses = mock(DriverLicenseRepository.class);
        employees = mock(EmployeeRepository.class);
        var documents = mock(DocumentRepository.class);
        service = new DriverLicenseService(
                licenses,
                new DriverLookup(employees),
                documents,
                new DriverLicenseMapper(),
                new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh", Clock.systemUTC()),
                Clock.systemUTC());
        Employee driver = new Employee();
        driver.setId(driverId);
        var role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setRole(role);
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        when(licenses.saveAndFlush(any(DriverLicense.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void createStoresLicenseAndReturnsOnlyMaskedNumber() {
        var view = service.create(
                driverId,
                request(
                        "VN1234567",
                        OffsetDateTime.parse("2024-01-01T00:00:00Z"),
                        OffsetDateTime.parse("2030-01-01T00:00:00Z"),
                        12));

        assertEquals("****4567", view.licenseNumber());
        var stored = ArgumentCaptor.forClass(DriverLicense.class);
        verify(licenses).saveAndFlush(stored.capture());
        assertEquals("VN1234567", stored.getValue().getLicenseNumber());
        assertEquals(
                DriverIdentifierFingerprint.license("VN1234567", driverId, "VN"),
                stored.getValue().getLicenseNumberHmac());
    }

    @Test
    void rejectsExpiryBeforeIssueAndInvalidPointsBeforePersistence() {
        assertThrows(
                ApiException.class,
                () -> service.create(
                        driverId,
                        request(
                                "VN1234567",
                                OffsetDateTime.parse("2025-01-01T00:00:00Z"),
                                OffsetDateTime.parse("2024-01-01T00:00:00Z"),
                                12)));
        assertThrows(
                ApiException.class,
                () -> service.create(
                        driverId,
                        request(
                                "VN1234567",
                                OffsetDateTime.parse("2024-01-01T00:00:00Z"),
                                OffsetDateTime.parse("2030-01-01T00:00:00Z"),
                                13)));
        verify(licenses, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDuplicateLicenseWithoutLoggingOrEchoingInput() {
        String hmac = DriverIdentifierFingerprint.license("VN1234567", driverId, "VN");
        when(licenses.existsByEmployee_IdAndLicenseNumberHmacAndIssuingCountry(driverId, hmac, "VN"))
                .thenReturn(true);

        ApiException error = assertThrows(
                ApiException.class,
                () -> service.create(
                        driverId,
                        request(
                                "VN1234567",
                                OffsetDateTime.parse("2024-01-01T00:00:00Z"),
                                OffsetDateTime.parse("2030-01-01T00:00:00Z"),
                                12)));
        assertEquals(409, error.getStatus().value());
        assertFalse(error.getMessage().contains("VN1234567"));
        verify(licenses, never()).saveAndFlush(any());
    }

    private static CreateDriverLicenseRequest request(
            String number, OffsetDateTime issued, OffsetDateTime expiry, Integer points) {
        return new CreateDriverLicenseRequest(
                number, "C", "", "VN", null, issued, expiry, "Hà Nội", points, null, null, null, null);
    }
}
