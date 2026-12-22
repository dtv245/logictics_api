package com.company.logicstic.integration.lark.auth;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantDataSourceService;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** The Lark login: sends the user to Lark, then turns the callback into an internal token. */
@Service
@RequiredArgsConstructor
public class LarkAuthService {
    private final LarkProperties properties;
    private final LarkAuthClient authClient;
    private final OAuthStateService states;
    private final EmployeeIdentityService identities;
    private final InternalTokenService tokens;
    private final ObjectProvider<TenantDataSourceService> tenantDataSources;

    public String getAuthorizeUrl(String returnTo) {
        return authClient.buildAuthorizeUrl(states.createState(returnTo), properties.redirectUri());
    }

    /**
     * Completes a login. The page to open afterwards comes from the signed state; a
     * separately supplied {@code requestedReturnTo} is never trusted to override it.
     */
    public LarkLoginResult handleCallback(
            String code, String state, String error, String errorDescription, String requestedReturnTo) {
        properties.requireEnabled();
        String returnTo = states.validateState(state);
        if (StringUtils.hasText(error)) {
            String desc = StringUtils.hasText(errorDescription) ? ": " + errorDescription : "";
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Lark login cancelled or rejected (" + error + desc + ")");
        }
        if (!StringUtils.hasText(code)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Authorization code is required");
        }

        String tenantId = resolveLoginTenant();
        LarkUserResponse larkUser =
                authClient.extractUser(authClient.exchangeCodeForToken(code, properties.redirectUri()));
        return logIn(resolveEmployee(larkUser, tenantId), larkUser, tenantId, returnTo);
    }

    private Employee resolveEmployee(LarkUserResponse larkUser, String tenantId) {
        Optional<String> previousTenant = TenantContext.getTenantId();
        try {
            TenantContext.setTenantId(tenantId);
            return identities.resolveEmployee(larkUser);
        } finally {
            previousTenant.ifPresentOrElse(TenantContext::setTenantId, TenantContext::clear);
        }
    }

    private LarkLoginResult logIn(Employee employee, LarkUserResponse larkUser, String tenantId, String returnTo) {
        String roleName = employee.getRole() != null
                        && StringUtils.hasText(employee.getRole().getName())
                ? employee.getRole().getName().toUpperCase(Locale.ROOT)
                : "EMPLOYEE";
        String displayName = StringUtils.hasText(larkUser.displayName())
                ? larkUser.displayName()
                : (employee.getFirstName() + " " + employee.getLastName()).trim();
        String subject =
                StringUtils.hasText(larkUser.openId()) ? larkUser.openId().trim() : "lark:" + employee.getId();
        String email = StringUtils.hasText(employee.getEmail()) ? employee.getEmail() : larkUser.effectiveEmail();
        String resolvedEmail = StringUtils.hasText(email) ? email.trim().toLowerCase(Locale.ROOT) : "";
        List<String> roles = List.of(roleName);

        return new LarkLoginResult(
                tokens.createInternalToken(subject, resolvedEmail, tenantId, roles, displayName, employee.getId()),
                "Bearer",
                properties.jwtTtl().toSeconds(),
                subject,
                resolvedEmail,
                tenantId,
                roles,
                returnTo,
                displayName,
                employee.getId());
    }

    private String resolveLoginTenant() {
        String tenant = properties.defaultTenantId();
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (TenantContext.getTenantId().filter(bound -> !bound.equals(tenant)).isPresent()
                || (authentication instanceof JwtAuthenticationToken jwt
                        && !tenant.equals(jwt.getToken().getClaimAsString("tenant")))) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "IDENTITY_TENANT_MISMATCH",
                    "Authenticated tenant does not match the configured login tenant");
        }
        TenantDataSourceService dataSources = tenantDataSources.getIfAvailable();
        if (dataSources != null) {
            try {
                dataSources.ensureTenantDataSource(tenant);
            } catch (IllegalArgumentException inactive) {
                throw new ApiException(HttpStatus.FORBIDDEN, "INVALID_TENANT_CONTEXT", "Login tenant is not available");
            } catch (IllegalStateException | DataAccessException unavailable) {
                throw new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE, "TENANT_UNAVAILABLE", "Login persistence is unavailable");
            }
        }
        return tenant;
    }

    public record LarkLoginResult(
            String accessToken,
            String tokenType,
            long expiresIn,
            String subject,
            String email,
            String tenantId,
            List<String> roles,
            String returnTo,
            String name,
            UUID employeeId) {}
}
