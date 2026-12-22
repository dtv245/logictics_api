package com.company.logicstic.integration.lark.auth;

import com.company.logicstic.common.Texts;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.LarkUserMapping;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LarkUserMappingRepository;
import io.jsonwebtoken.Claims;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Which employee a Lark account belongs to, and whether that employee may still use the application. */
@Component
public class EmployeeIdentityService {
    private static final Logger log = LoggerFactory.getLogger(EmployeeIdentityService.class);

    /** Both repositories are missing when the application runs without a database. */
    private final EmployeeRepository employees;

    private final LarkUserMappingRepository mappings;

    public EmployeeIdentityService(
            @Autowired(required = false) EmployeeRepository employees,
            @Autowired(required = false) LarkUserMappingRepository mappings) {
        this.employees = employees;
        this.mappings = mappings;
    }

    /**
     * Revalidates the authoritative employee state on every request. A token minted
     * while the employee was active therefore stops working immediately after the
     * employee is disabled, deleted, or has its role removed.
     *
     * <p>Tokens without an {@code employee_id} claim are legacy or synthetic
     * identities and have no server-side record to revalidate.
     */
    public void validateCurrentIdentity(Claims claims, List<String> tokenRoles) {
        String rawEmployeeId = claims.get("employee_id", String.class);
        if (!StringUtils.hasText(rawEmployeeId) || employees == null) {
            return;
        }
        Employee employee = employees
                .findByIdWithRole(parseEmployeeId(rawEmployeeId))
                .orElseThrow(
                        () -> unauthorized("IDENTITY_EMPLOYEE_NOT_FOUND", "Authenticated employee no longer exists"));
        if (!"ACTIVE".equalsIgnoreCase(employee.getStatus())) {
            throw unauthorized("IDENTITY_EMPLOYEE_INACTIVE", "Authenticated employee is not active");
        }
        String email = claims.get("email", String.class);
        if (StringUtils.hasText(email)
                && StringUtils.hasText(employee.getEmail())
                && !employee.getEmail().trim().equalsIgnoreCase(email.trim())) {
            throw unauthorized("IDENTITY_EMPLOYEE_CHANGED", "Authenticated employee identity no longer matches");
        }
        if (employee.getRole() != null
                && StringUtils.hasText(employee.getRole().getName())
                && !grants(tokenRoles, employee.getRole().getName())) {
            throw unauthorized(
                    "IDENTITY_ROLE_CHANGED", "Authenticated employee permissions have changed; sign in again");
        }
    }

    private static UUID parseEmployeeId(String value) {
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException invalid) {
            throw unauthorized("IDENTITY_EMPLOYEE_INVALID", "Authenticated employee claim is invalid");
        }
    }

    private static boolean grants(List<String> tokenRoles, String currentRole) {
        String expected = currentRole.trim().toUpperCase(Locale.ROOT);
        return tokenRoles != null
                && tokenRoles.stream()
                        .filter(StringUtils::hasText)
                        .map(role -> role.trim().toUpperCase(Locale.ROOT))
                        .map(role -> role.startsWith("ROLE_") ? role.substring("ROLE_".length()) : role)
                        .anyMatch(expected::equals);
    }

    /** Finds the employee of a Lark account. A mapping entered by email is bound to the account at its first login. */
    public Employee resolveEmployee(LarkUserResponse larkUser) {
        if (larkUser == null || mappings == null) {
            throw employeeNotLinked();
        }

        Optional<LarkUserMapping> existingMapping = findExistingMapping(larkUser);
        if (existingMapping.isPresent()) {
            LarkUserMapping mapping = existingMapping.get();
            Employee employee = requireLoginEmployee(mapping);
            if (!StringUtils.hasText(mapping.getOpenId()) && StringUtils.hasText(larkUser.openId())) {
                return bindFirstOpenId(mapping, larkUser, employee, normalizeEmail(mapping.getEmail()));
            }
            return employee;
        }

        String email = larkUser.effectiveEmail();
        if (!StringUtils.hasText(email)) {
            throw employeeNotLinked();
        }
        String normalizedEmail = normalizeEmail(email);
        List<LarkUserMapping> emailMappings = mappings.findAllByEmailWithEmployee(normalizedEmail);
        if (emailMappings.size() != 1) {
            log.warn("Lark user has no unique pre-created email mapping");
            throw employeeNotLinked();
        }

        LarkUserMapping mapping = emailMappings.getFirst();
        Employee employee = requireLoginEmployee(mapping);
        if (StringUtils.hasText(mapping.getOpenId())) {
            // Another first-login request can bind this pre-created row between the
            // identity lookup above and the email lookup. Accept only if the stable
            // identity now resolves to the same employee.
            return requireSameEmployeeMapping(larkUser, employee);
        }
        return bindFirstOpenId(mapping, larkUser, employee, normalizedEmail);
    }

    private Optional<LarkUserMapping> findExistingMapping(LarkUserResponse larkUser) {
        if (StringUtils.hasText(larkUser.openId())) {
            Optional<LarkUserMapping> byOpenId =
                    mappings.findByOpenIdWithEmployee(larkUser.openId().trim());
            if (byOpenId.isPresent()) {
                return byOpenId;
            }
        }
        if (StringUtils.hasText(larkUser.unionId())) {
            return mappings.findByUnionIdWithEmployee(larkUser.unionId().trim());
        }
        return Optional.empty();
    }

    private Employee bindFirstOpenId(
            LarkUserMapping mapping, LarkUserResponse larkUser, Employee employee, String email) {
        String openId = Texts.blankToNull(larkUser.openId());
        String unionId = Texts.blankToNull(larkUser.unionId());
        String larkUserId = Texts.blankToNull(larkUser.userId());
        if (openId == null
                || contradicts(mapping.getOpenId(), openId)
                || contradicts(mapping.getUnionId(), unionId)
                || contradicts(mapping.getLarkUserId(), larkUserId)) {
            throw employeeNotLinked();
        }

        try {
            int updated = mappings.bindFirstOpenIdIfMissing(mapping.getId(), openId, unionId, larkUserId, email);
            if (updated == 1) {
                return employee;
            }
        } catch (DataIntegrityViolationException conflict) {
            log.info("Concurrent Lark identity binding detected");
        }

        return requireSameEmployeeMapping(larkUser, employee);
    }

    private static boolean contradicts(String stored, String received) {
        return StringUtils.hasText(stored) && received != null && !received.equals(stored.trim());
    }

    private Employee requireSameEmployeeMapping(LarkUserResponse larkUser, Employee employee) {
        Optional<LarkUserMapping> concurrent = findExistingMapping(larkUser);
        if (concurrent.isPresent()
                && concurrent.get().getEmployee() != null
                && employee.getId().equals(concurrent.get().getEmployee().getId())) {
            return requireLoginEmployee(concurrent.get());
        }
        throw employeeNotLinked();
    }

    private static Employee requireLoginEmployee(LarkUserMapping mapping) {
        Employee employee = mapping.getEmployee();
        if (employee == null || !"ACTIVE".equalsIgnoreCase(employee.getStatus())) {
            log.warn("Lark mapping refers to a missing or inactive employee");
            throw employeeNotLinked();
        }
        if (employee.getEmployeeType() == EmployeeType.DRIVER) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "DRIVER_LOGIN_NOT_ALLOWED",
                    "Driver records cannot sign in through Lark; only office staff accounts may sign in");
        }
        return employee;
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static ApiException employeeNotLinked() {
        return new ApiException(
                HttpStatus.FORBIDDEN, "LARK_EMPLOYEE_NOT_LINKED", "No active employee is linked to this Lark account");
    }

    private static ApiException unauthorized(String code, String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, code, message);
    }
}
