package com.company.logicstic.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.company.logicstic.tenancy.TenantContext;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Signs tests in the way LarkAuthenticationFilter signs requests in: the email is the name and a tenant is bound. */
final class TestIdentity {
    private static final String TENANT = "test-tenant";

    private TestIdentity() {}

    /** For one MockMvc request; the filter chain unbinds the tenant when the request ends. */
    static RequestPostProcessor employee(String email, String... roles) {
        return request -> {
            TenantContext.setTenantId(TENANT);
            return user(email).roles(roles).postProcessRequest(request);
        };
    }

    /** For service calls on this thread. */
    static void signIn(String email, String role) {
        TenantContext.setTenantId(TENANT);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        email, "test", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    static void signOut() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }
}
