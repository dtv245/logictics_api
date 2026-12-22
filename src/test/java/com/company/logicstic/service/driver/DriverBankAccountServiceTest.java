package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.driverprofile.CreateDriverBankAccountRequest;
import com.company.logicstic.entity.DriverBankAccount;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.mapper.DriverBankAccountMapper;
import com.company.logicstic.repository.DriverBankAccountRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverBankAccountServiceTest {
    private final UUID driverId = UUID.randomUUID();
    private DriverBankAccountRepository accounts;
    private DriverBankAccountService service;
    private DriverBankAccount oldPrimary;

    @BeforeEach
    void setUp() {
        accounts = mock(DriverBankAccountRepository.class);
        var employees = mock(EmployeeRepository.class);
        service = new DriverBankAccountService(accounts, new DriverLookup(employees), new DriverBankAccountMapper());
        Employee driver = new Employee();
        driver.setId(driverId);
        TenantRole role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setRole(role);
        oldPrimary = new DriverBankAccount();
        oldPrimary.setId(UUID.randomUUID());
        oldPrimary.setEmployee(driver);
        oldPrimary.setPrimary(true);
        oldPrimary.setActive(true);
        oldPrimary.setAccountNumber("12345678");
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        when(accounts.findFirstByEmployee_IdAndPrimaryTrueAndActiveTrue(driverId))
                .thenReturn(Optional.of(oldPrimary));
        when(accounts.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void promotingNewBankAccountReleasesOldPrimaryAndMasksItsNumber() {
        var view = service.create(
                driverId, new CreateDriverBankAccountRequest("Ngân hàng A", "87654321", "NGUYEN AN", true));
        assertEquals("****4321", view.accountNumber());
        assertTrue(view.primary());
        assertFalse(oldPrimary.isPrimary());
        var saved = ArgumentCaptor.forClass(DriverBankAccount.class);
        verify(accounts, times(2)).saveAndFlush(saved.capture());
        assertSame(oldPrimary, saved.getAllValues().getFirst());
        assertTrue(saved.getAllValues().getLast().isPrimary());
    }
}
