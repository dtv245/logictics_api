package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.DriverIdentifierFingerprint;
import com.company.logicstic.dto.driverprofile.CreateDriverInsuranceRequest;
import com.company.logicstic.entity.DriverInsurance;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.DriverInsuranceMapper;
import com.company.logicstic.repository.DriverInsuranceRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverInsuranceServiceTest {
    private final UUID driverId = UUID.randomUUID();
    private DriverInsuranceRepository insurances;
    private DriverInsuranceService service;

    @BeforeEach
    void setUp() {
        insurances = mock(DriverInsuranceRepository.class);
        var employees = mock(EmployeeRepository.class);
        service = new DriverInsuranceService(
                insurances,
                new DriverLookup(employees),
                new DriverInsuranceMapper(),
                new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh", Clock.systemUTC()));
        Employee driver = new Employee();
        driver.setId(driverId);
        TenantRole role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setRole(role);
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        when(insurances.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void storesBothInsuranceIdentifiersAndOnlyReturnsMasks() {
        var view = service.create(
                driverId,
                new CreateDriverInsuranceRequest(
                        "1234567890",
                        "ABC1234567",
                        "Bệnh viện A",
                        LocalDate.of(2025, 1, 1),
                        null,
                        "ACTIVE",
                        "ACTIVE",
                        "ACTIVE",
                        new BigDecimal("8000000.00"),
                        LocalDate.of(2026, 12, 31),
                        null));
        assertEquals("****7890", view.socialInsuranceNumber());
        assertEquals("****4567", view.healthInsuranceCardNumber());

        var stored = ArgumentCaptor.forClass(DriverInsurance.class);
        verify(insurances).saveAndFlush(stored.capture());
        assertEquals("1234567890", stored.getValue().getSocialInsuranceNumber());
        assertEquals("ABC1234567", stored.getValue().getHealthInsuranceCardNumber());
        assertEquals(
                DriverIdentifierFingerprint.identifier("1234567890", "driver-social-insurance-number"),
                stored.getValue().getSocialInsuranceNumberHmac());
        assertEquals(
                DriverIdentifierFingerprint.identifier("ABC1234567", "driver-health-insurance-card"),
                stored.getValue().getHealthInsuranceCardNumberHmac());
    }

    @Test
    void rejectsEndBeforeStartWithoutPersistence() {
        assertThrows(
                ApiException.class,
                () -> service.create(
                        driverId,
                        new CreateDriverInsuranceRequest(
                                null,
                                null,
                                null,
                                LocalDate.of(2025, 2, 1),
                                LocalDate.of(2025, 1, 1),
                                null,
                                null,
                                null,
                                null,
                                null,
                                null)));
        verify(insurances, never()).saveAndFlush(any());
    }
}
