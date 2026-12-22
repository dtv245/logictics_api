package com.company.logicstic.service.employee;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.employee.CreateEmployeeRequest;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TenantRoleRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class EmployeeServiceDriverTypeTest {
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final TenantRoleRepository roles = mock(TenantRoleRepository.class);
    private final EmployeeService service = new EmployeeService(employees, roles);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createDriverSetsDriverTypeAndNeverPersistsRoleId() {
        UUID suppliedRoleId = UUID.randomUUID();
        when(employees.save(any(Employee.class))).thenAnswer(invocation -> {
            Employee employee = invocation.getArgument(0);
            employee.setId(UUID.randomUUID());
            return employee;
        });

        service.createDriver(request(suppliedRoleId));

        ArgumentCaptor<Employee> saved = ArgumentCaptor.forClass(Employee.class);
        verify(employees).save(saved.capture());
        assertEquals(EmployeeType.DRIVER, saved.getValue().getEmployeeType());
        assertNull(saved.getValue().getRole());
        verifyNoInteractions(roles);
    }

    @Test
    void genericEmployeeCreationRejectsDriverRole() {
        authenticate("ADMIN");
        UUID driverRoleId = UUID.randomUUID();
        TenantRole driverRole = new TenantRole();
        driverRole.setId(driverRoleId);
        driverRole.setNormalizedName("DRIVER");
        when(roles.findById(driverRoleId)).thenReturn(Optional.of(driverRole));

        assertThrows(BadRequestException.class, () -> service.create(request(driverRoleId)));
        verify(employees, never()).save(any(Employee.class));
    }

    @Test
    void dispatcherCannotAssignRoleWhenCreatingEmployee() {
        UUID roleId = UUID.randomUUID();
        when(employees.existsByEmail("driver-type@example.test")).thenReturn(false);
        when(employees.save(any(Employee.class))).thenAnswer(invocation -> {
            Employee employee = invocation.getArgument(0);
            employee.setId(UUID.randomUUID());
            return employee;
        });
        authenticate("DISPATCHER");

        ForbiddenException denied = assertThrows(ForbiddenException.class, () -> service.create(request(roleId)));
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatus());
        verify(employees, never()).save(any(Employee.class));
        verifyNoInteractions(roles);
    }

    @Test
    void dispatcherCannotChangeOrClearAnExistingEmployeeRole() {
        UUID currentRoleId = UUID.randomUUID();
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, role(currentRoleId, "DISPATCHER"));
        when(employees.findById(employeeId)).thenReturn(Optional.of(employee));
        when(employees.save(any(Employee.class))).thenAnswer(invocation -> invocation.getArgument(0));
        authenticate("DISPATCHER");

        ForbiddenException denied =
                assertThrows(ForbiddenException.class, () -> service.update(employeeId, request(null)));
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatus());
        verify(employees, never()).save(any(Employee.class));
    }

    @Test
    void adminCanAssignRoleAndDispatcherCanPreserveAnUnchangedRole() {
        UUID roleId = UUID.randomUUID();
        TenantRole role = role(roleId, "DISPATCHER");
        when(employees.existsByEmail("driver-type@example.test")).thenReturn(false);
        when(roles.findById(roleId)).thenReturn(Optional.of(role));
        when(employees.save(any(Employee.class))).thenAnswer(invocation -> {
            Employee employee = invocation.getArgument(0);
            employee.setId(UUID.randomUUID());
            return employee;
        });
        authenticate("ADMIN");

        assertEquals(roleId, service.create(request(roleId)).roleId());

        UUID employeeId = UUID.randomUUID();
        when(employees.findById(employeeId)).thenReturn(Optional.of(employee(employeeId, role)));
        authenticate("DISPATCHER");
        assertEquals(roleId, service.update(employeeId, request(roleId)).roleId());
    }

    private static Employee employee(UUID id, TenantRole role) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setEmail("driver-type@example.test");
        employee.setFirstName("Test");
        employee.setLastName("Employee");
        employee.setSalaryType("HOURLY");
        employee.setStatus("ACTIVE");
        employee.setJoinedDate(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        employee.setSalaryAmount(BigDecimal.ZERO);
        employee.setSalaryCurrency("VND");
        employee.setRole(role);
        return employee;
    }

    private static TenantRole role(UUID id, String name) {
        TenantRole role = new TenantRole();
        role.setId(id);
        role.setName(name);
        role.setNormalizedName(name);
        return role;
    }

    private static void authenticate(String role) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        "fixture", "", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private static CreateEmployeeRequest request(UUID roleId) {
        return new CreateEmployeeRequest(
                "driver-type@example.test",
                "Test",
                "Driver",
                null,
                "HOURLY",
                "ACTIVE",
                OffsetDateTime.parse("2026-01-01T00:00:00Z"),
                roleId,
                BigDecimal.ZERO,
                "VND",
                null,
                null,
                null,
                null,
                null,
                null);
    }
}
