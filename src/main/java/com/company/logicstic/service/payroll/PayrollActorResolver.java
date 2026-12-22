package com.company.logicstic.service.payroll;

import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Tells payroll staff from employees who may only read their own payslips. */
@Component
public class PayrollActorResolver {

    private static final Set<String> PAYROLL_ROLES =
            Set.of("ROLE_ADMIN", "ROLE_ACCOUNTANT", "ROLE_PAYROLL", "ROLE_PAYROLL_MANAGER");

    public boolean hasPayrollRole(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> PAYROLL_ROLES.contains(authority.getAuthority()));
    }
}
