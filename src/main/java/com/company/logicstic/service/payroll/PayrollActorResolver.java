package com.company.logicstic.service.payroll;

import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.repository.EmployeeRepository;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Resolves the authenticated payroll actor. Kept out of controllers so the same
 * authorization rules apply to every payroll entry point.
 */
@Component
public class PayrollActorResolver {

    private static final Set<String> PAYROLL_ROLES =
            Set.of("ROLE_ADMIN", "ROLE_ACCOUNTANT", "ROLE_PAYROLL", "ROLE_PAYROLL_MANAGER");

    private final EmployeeRepository employees;

    public PayrollActorResolver(EmployeeRepository employees) {
        this.employees = employees;
    }

    public UUID requireActor(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new ForbiddenException("Authenticated payslip employee required");
        }
        return employees
                .findByEmail(authentication.getName())
                .orElseThrow(() -> new ForbiddenException("Payslip actor must map to an employee"))
                .getId();
    }

    public boolean hasPayrollRole(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> PAYROLL_ROLES.contains(authority.getAuthority()));
    }
}
