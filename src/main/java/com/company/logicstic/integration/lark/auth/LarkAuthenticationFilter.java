package com.company.logicstic.integration.lark.auth;

import com.company.logicstic.config.SecurityResponses;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ErrorLog;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantDataSourceService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/** Signs in the sender of a request that carries an internal token, and binds the token's tenant. */
@Component
public class LarkAuthenticationFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(LarkAuthenticationFilter.class);
    private static final String BEARER = "Bearer ";

    private final InternalTokenService tokens;
    private final EmployeeIdentityService identities;
    private final boolean tenancyEnabled;
    private final ObjectProvider<TenantDataSourceService> tenants;

    public LarkAuthenticationFilter(
            InternalTokenService tokens,
            EmployeeIdentityService identities,
            @Value("${app.tenancy.enabled:false}") boolean tenancyEnabled,
            ObjectProvider<TenantDataSourceService> tenants) {
        this.tokens = tokens;
        this.identities = identities;
        this.tenancyEnabled = tenancyEnabled;
        this.tenants = tenants;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null
                && header.startsWith(BEARER)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                signIn(header.substring(BEARER.length()).trim());
            } catch (JwtException | IllegalArgumentException ex) {
                reject(request, response, 401, "UNAUTHORIZED", "Authentication token is invalid or expired", ex);
                return;
            } catch (ApiException ex) {
                reject(request, response, ex.getStatus().value(), ex.getCode(), ex.getMessage(), ex);
                return;
            } catch (RuntimeException ex) {
                reject(request, response, 500, "INTERNAL_ERROR", "An unexpected error occurred", ex);
                return;
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            // Clean up thread-local tenant if set by this filter
            TenantContext.clear();
        }
    }

    private static void reject(
            HttpServletRequest request,
            HttpServletResponse response,
            int status,
            String code,
            String message,
            RuntimeException cause)
            throws IOException {
        // A disconnected client may make response writing fail; clear first.
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        ErrorLog.write(log, status, code, cause, request);
        SecurityResponses.write(request, response, status, code, message);
    }

    private void signIn(String token) {
        Claims claims = tokens.validateInternalToken(token);
        String email = claims.get("email", String.class);
        String tenant = claims.get("tenant", String.class);
        if (!StringUtils.hasText(claims.getSubject()) || !StringUtils.hasText(email) || !StringUtils.hasText(tenant)) {
            throw new IllegalArgumentException("Authenticated identity claims are incomplete");
        }
        if (TenantContext.getTenantId().filter(bound -> !bound.equals(tenant)).isPresent()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "IDENTITY_TENANT_MISMATCH", "Authenticated tenant boundary does not match");
        }
        List<String> roles = roles(claims);

        // Bind the tenant before authoritative employee revalidation so the
        // tenant-scoped employee lookup cannot read another tenant's database.
        TenantContext.setTenantId(tenant);
        if (tenancyEnabled) {
            registerDataSource(tenant);
        }
        identities.validateCurrentIdentity(claims, roles);

        SecurityContextHolder.getContext().setAuthentication(authentication(token, claims, email, roles));
    }

    private static List<String> roles(Claims claims) {
        List<?> roles = claims.get("roles", List.class);
        if (roles == null) {
            return List.of();
        }
        if (roles.stream().anyMatch(role -> !(role instanceof String))) {
            throw new IllegalArgumentException("Identity roles are invalid");
        }
        return roles.stream().map(String.class::cast).toList();
    }

    /**
     * This filter runs before TenantJwtClaimFilter, so it registers the tenant's pool;
     * otherwise the routing DataSource fails with an IllegalStateException that used to
     * surface as a 500.
     */
    private void registerDataSource(String tenant) {
        TenantDataSourceService service = tenants.getIfAvailable();
        try {
            if (service == null) {
                throw new IllegalStateException("Tenant datasource service is unavailable");
            }
            service.ensureTenantDataSource(tenant);
        } catch (IllegalArgumentException inactiveTenant) {
            throw rejection(
                    HttpStatus.FORBIDDEN,
                    "INVALID_TENANT_CONTEXT",
                    "Authenticated tenant is not available",
                    inactiveTenant);
        } catch (IllegalStateException | DataAccessException unavailable) {
            throw rejection(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "TENANT_UNAVAILABLE",
                    "Tenant persistence is unavailable",
                    unavailable);
        }
    }

    private static ApiException rejection(HttpStatus status, String code, String message, RuntimeException cause) {
        ApiException rejection = new ApiException(status, code, message);
        rejection.initCause(cause);
        return rejection;
    }

    /**
     * Retains the validated subject/tenant claims through the shared Spring principal.
     * Existing financial actor lookups still use the email as the name.
     */
    private static JwtAuthenticationToken authentication(
            String token, Claims claims, String email, List<String> roles) {
        List<SimpleGrantedAuthority> authorities = roles.stream()
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .map(SimpleGrantedAuthority::new)
                .toList();
        Jwt principal = Jwt.withTokenValue(token)
                .header("typ", "JWT")
                .claims(values -> values.putAll(claims))
                .issuedAt(instant(claims.getIssuedAt()))
                .expiresAt(instant(claims.getExpiration()))
                .build();
        return new JwtAuthenticationToken(principal, authorities, email);
    }

    private static Instant instant(Date date) {
        return date == null ? null : date.toInstant();
    }
}
