package com.company.logicstic.integration.lark.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LarkUserMappingRepository;
import io.jsonwebtoken.Claims;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Which tokens still belong to an active employee. {@link LarkAuthServiceTest} covers the login itself. */
class EmployeeIdentityServiceTest {
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final EmployeeIdentityService identities =
            new EmployeeIdentityService(employees, mock(LarkUserMappingRepository.class));

    @Test
    void revalidationRejectsDisabledEmployeeEvenWhileTokenIsNotExpired() {
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, "user@example.test", "ACTIVE", "DISPATCHER");
        employee.setStatus("INACTIVE");
        when(employees.findByIdWithRole(employeeId)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> identities.validateCurrentIdentity(
                        claims(employeeId, "user@example.test"), List.of("DISPATCHER")))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_EMPLOYEE_INACTIVE"));
    }

    @Test
    void revalidationRejectsDeletedEmployee() {
        UUID employeeId = UUID.randomUUID();
        when(employees.findByIdWithRole(employeeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> identities.validateCurrentIdentity(
                        claims(employeeId, "user@example.test"), List.of("DISPATCHER")))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void revalidationRejectsRoleRemovedAfterTokenWasIssued() {
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, "user@example.test", "ACTIVE", "ACCOUNTANT");
        when(employees.findByIdWithRole(employeeId)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> identities.validateCurrentIdentity(
                        claims(employeeId, "user@example.test"), List.of("DISPATCHER")))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_ROLE_CHANGED"));
    }

    @Test
    void revalidationAcceptsCurrentActiveEmployeeAndRole() {
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, "user@example.test", "ACTIVE", "DISPATCHER");
        when(employees.findByIdWithRole(employeeId)).thenReturn(Optional.of(employee));

        identities.validateCurrentIdentity(claims(employeeId, "user@example.test"), List.of("DISPATCHER"));

        verify(employees).findByIdWithRole(employeeId);
    }

    @Test
    void revalidationSkipsTokensWithoutEmployeeClaim() {
        Claims claims = mock(Claims.class);
        when(claims.get("employee_id", String.class)).thenReturn(null);

        identities.validateCurrentIdentity(claims, List.of("DISPATCHER"));

        verifyNoInteractions(employees);
    }

    private Claims claims(UUID employeeId, String email) {
        Claims claims = mock(Claims.class);
        when(claims.get("employee_id", String.class)).thenReturn(employeeId.toString());
        // Some validation paths reject before the email claim is read.
        Mockito.lenient().when(claims.get("email", String.class)).thenReturn(email);
        return claims;
    }

    private Employee employee(UUID id, String email, String status, String roleName) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setEmail(email);
        employee.setFirstName("Test");
        employee.setLastName("User");
        employee.setStatus(status);
        TenantRole role = new TenantRole();
        role.setId(UUID.randomUUID());
        role.setName(roleName);
        role.setNormalizedName(roleName.toLowerCase(Locale.ROOT));
        employee.setRole(role);
        return employee;
    }

    @Test
    void revalidationRejectsATokenIssuedForAnotherEmailOrWithABrokenEmployeeId() {
        UUID employeeId = UUID.randomUUID();
        when(employees.findByIdWithRole(employeeId))
                .thenReturn(Optional.of(employee(employeeId, "new@example.test", "ACTIVE", "DISPATCHER")));

        assertThatThrownBy(() -> identities.validateCurrentIdentity(
                        claims(employeeId, "old@example.test"), List.of("DISPATCHER")))
                .satisfies(
                        error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_EMPLOYEE_CHANGED"));

        Claims broken = mock(Claims.class);
        when(broken.get("employee_id", String.class)).thenReturn("not-a-uuid");
        assertThatThrownBy(() -> identities.validateCurrentIdentity(broken, List.of("DISPATCHER")))
                .satisfies(
                        error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_EMPLOYEE_INVALID"));
    }
}
