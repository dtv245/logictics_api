package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.driverprofile.CreateDriverEmergencyContactRequest;
import com.company.logicstic.entity.DriverEmergencyContact;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.DriverEmergencyContactMapper;
import com.company.logicstic.repository.DriverEmergencyContactRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverEmergencyContactServiceTest {
    private final UUID driverId = UUID.randomUUID();
    private DriverEmergencyContactRepository contacts;
    private DriverEmergencyContactService service;
    private DriverEmergencyContact existingPrimary;

    @BeforeEach
    void setUp() {
        contacts = mock(DriverEmergencyContactRepository.class);
        var employees = mock(EmployeeRepository.class);
        service = new DriverEmergencyContactService(
                contacts, new DriverLookup(employees), new DriverEmergencyContactMapper());
        Employee driver = new Employee();
        driver.setId(driverId);
        TenantRole role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setRole(role);
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        existingPrimary = new DriverEmergencyContact();
        existingPrimary.setId(UUID.randomUUID());
        existingPrimary.setEmployee(driver);
        existingPrimary.setPrimaryContact(true);
        existingPrimary.setActive(true);
        when(contacts.findFirstByEmployee_IdAndPrimaryContactTrueAndActiveTrue(driverId))
                .thenReturn(Optional.of(existingPrimary));
        when(contacts.saveAndFlush(any(DriverEmergencyContact.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void promotingNewContactReleasesTheExistingPrimaryFirst() {
        var view = service.create(
                driverId, new CreateDriverEmergencyContactRequest("Nguyễn An", "Parent", "+84901234567", null, true));

        assertTrue(view.primary());
        assertFalse(existingPrimary.isPrimaryContact());
        var saved = ArgumentCaptor.forClass(DriverEmergencyContact.class);
        verify(contacts, times(2)).saveAndFlush(saved.capture());
        assertSame(existingPrimary, saved.getAllValues().getFirst());
        assertTrue(saved.getAllValues().getLast().isPrimaryContact());
    }

    @Test
    void rejectsUnsupportedSortBeforeQueryingContactList() {
        assertThrows(ApiException.class, () -> service.list(driverId, 1, 20, "phoneNumber", false));
        verify(contacts, never()).findByEmployee_IdAndActiveTrue(any(), any());
    }
}
