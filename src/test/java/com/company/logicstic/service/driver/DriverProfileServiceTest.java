package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.DriverIdentifierFingerprint;
import com.company.logicstic.dto.driverprofile.UpsertDriverProfileRequest;
import com.company.logicstic.entity.DriverProfile;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.DriverProfileMapper;
import com.company.logicstic.repository.DriverProfileRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverProfileServiceTest {
    private final UUID driverId = UUID.randomUUID();
    private DriverProfileRepository profiles;
    private DriverProfileService service;

    @BeforeEach
    void setUp() {
        profiles = mock(DriverProfileRepository.class);
        var employees = mock(EmployeeRepository.class);
        service = new DriverProfileService(profiles, new DriverLookup(employees), new DriverProfileMapper());
        var driver = new Employee();
        driver.setId(driverId);
        var role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setRole(role);
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        when(profiles.findByEmployee_Id(driverId)).thenReturn(Optional.empty());
        when(profiles.saveAndFlush(any(DriverProfile.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void upsertStoresIdentifiersAndReturnsOnlyMasks() {
        var view = service.upsert(driverId, request("123456789012", "1234567890", null));
        assertEquals("****9012", view.nationalIdNumber());
        assertEquals("****7890", view.personalTaxCode());
        var stored = ArgumentCaptor.forClass(DriverProfile.class);
        verify(profiles).saveAndFlush(stored.capture());
        assertEquals("123456789012", stored.getValue().getNationalIdNumber());
        assertEquals("1234567890", stored.getValue().getPersonalTaxCode());
        assertEquals(
                DriverIdentifierFingerprint.identifier("123456789012", "driver-national-id"),
                stored.getValue().getNationalIdNumberHmac());
        assertEquals(
                DriverIdentifierFingerprint.identifier("1234567890", "driver-personal-tax-code"),
                stored.getValue().getPersonalTaxCodeHmac());
    }

    @Test
    void rejectsDuplicateIdentifierAndFutureIssuedDateWithoutPersistence() {
        String hmac = DriverIdentifierFingerprint.identifier("123456789012", "driver-national-id");
        when(profiles.existsByNationalIdNumberHmac(hmac)).thenReturn(true);
        ApiException duplicate =
                assertThrows(ApiException.class, () -> service.upsert(driverId, request("123456789012", null, null)));
        assertEquals(409, duplicate.getStatus().value());
        assertFalse(duplicate.getMessage().contains("123456789012"));

        ApiException futureDate = assertThrows(
                ApiException.class,
                () -> service.upsert(
                        driverId, request(null, null, LocalDate.now().plusDays(1))));
        assertEquals(400, futureDate.getStatus().value());
        verify(profiles, never()).saveAndFlush(any());
    }

    @Test
    void preservesExistingIdentifierWhenMaskedValueIsReturnedByTheView() {
        DriverProfile stored = new DriverProfile();
        stored.setId(UUID.randomUUID());
        stored.setEmployee(employee());
        stored.setNationalIdNumber("123456789012");
        stored.setNationalIdNumberHmac(DriverIdentifierFingerprint.identifier("123456789012", "driver-national-id"));
        when(profiles.findByEmployee_Id(driverId)).thenReturn(Optional.of(stored));
        when(profiles.existsByNationalIdNumberHmacAndIdNot(any(), any())).thenReturn(false);

        var view = service.upsert(driverId, request("****9012", null, null));
        assertEquals("****9012", view.nationalIdNumber());
        assertEquals("123456789012", stored.getNationalIdNumber());
    }

    private Employee employee() {
        Employee employee = new Employee();
        employee.setId(driverId);
        return employee;
    }

    private static UpsertDriverProfileRequest request(String nationalId, String taxCode, LocalDate issuedDate) {
        return new UpsertDriverProfileRequest(
                LocalDate.of(1985, 5, 2),
                "MALE",
                "Vietnam",
                "MARRIED",
                "HIGH_SCHOOL",
                nationalId,
                issuedDate,
                "Hà Nội",
                taxCode,
                null,
                null,
                null,
                null);
    }
}
