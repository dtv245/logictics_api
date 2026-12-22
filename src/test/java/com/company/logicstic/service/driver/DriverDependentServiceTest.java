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
import com.company.logicstic.dto.driverprofile.CreateDriverDependentRequest;
import com.company.logicstic.entity.DriverDependent;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.DriverDependentMapper;
import com.company.logicstic.repository.DriverDependentRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverDependentServiceTest {
    private final UUID driverId = UUID.randomUUID();
    private DriverDependentRepository dependents;
    private DriverDependentService service;

    @BeforeEach
    void setUp() {
        dependents = mock(DriverDependentRepository.class);
        var employees = mock(EmployeeRepository.class);
        service = new DriverDependentService(dependents, new DriverLookup(employees), new DriverDependentMapper());
        Employee driver = new Employee();
        driver.setId(driverId);
        TenantRole role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setRole(role);
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        when(dependents.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void storesDependentIdentifiersAndReturnsMaskedView() {
        var view = service.create(
                driverId,
                new CreateDriverDependentRequest(
                        "Nguyễn An",
                        "Child",
                        LocalDate.of(2015, 1, 2),
                        "079123456789",
                        "1234567890",
                        LocalDate.of(2025, 1, 1),
                        null));
        assertEquals("****6789", view.nationalIdNumber());
        assertEquals("****7890", view.taxCode());
        var stored = ArgumentCaptor.forClass(DriverDependent.class);
        verify(dependents).saveAndFlush(stored.capture());
        assertEquals("079123456789", stored.getValue().getNationalIdNumber());
        assertEquals("1234567890", stored.getValue().getTaxCode());
        assertEquals(
                DriverIdentifierFingerprint.identifier("079123456789", "driver-dependent-national-id"),
                stored.getValue().getNationalIdNumberHmac());
        assertEquals(
                DriverIdentifierFingerprint.identifier("1234567890", "driver-dependent-tax-code"),
                stored.getValue().getTaxCodeHmac());
    }

    @Test
    void rejectsDeductionEndWithoutStartBeforePersistence() {
        assertThrows(
                ApiException.class,
                () -> service.create(
                        driverId,
                        new CreateDriverDependentRequest(
                                "Nguyễn An", "Child", null, null, null, null, LocalDate.of(2025, 1, 1))));
        verify(dependents, never()).saveAndFlush(any());
    }
}
