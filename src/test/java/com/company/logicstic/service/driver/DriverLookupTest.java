package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DriverLookupTest {
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final DriverLookup drivers = new DriverLookup(employees);
    private final UUID id = UUID.randomUUID();

    @Test
    void onlyRequireForUpdateLocksTheRow() {
        var driver = employee(EmployeeType.DRIVER);
        when(employees.findById(id)).thenReturn(Optional.of(driver));
        when(employees.findByIdForUpdate(id)).thenReturn(Optional.of(driver));
        assertSame(driver, drivers.require(id));
        verify(employees, never()).findByIdForUpdate(id);
        assertSame(driver, drivers.requireForUpdate(id));
        verify(employees).findByIdForUpdate(id);
    }

    @Test
    void officeStaffAndUnknownIdsAreBothNotFound() {
        when(employees.findById(id)).thenReturn(Optional.of(employee(null)));
        when(employees.findByIdForUpdate(id)).thenReturn(Optional.empty());
        String expected = "Driver not found: " + id;
        assertEquals(
                expected,
                assertThrows(ResourceNotFoundException.class, () -> drivers.require(id))
                        .getMessage());
        assertEquals(
                expected,
                assertThrows(ResourceNotFoundException.class, () -> drivers.requireForUpdate(id))
                        .getMessage());
    }

    private static Employee employee(EmployeeType type) {
        var employee = new Employee();
        employee.setEmployeeType(type);
        return employee;
    }
}
