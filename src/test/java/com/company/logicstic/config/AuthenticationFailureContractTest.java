package com.company.logicstic.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.integration.lark.auth.EmployeeIdentityService;
import com.company.logicstic.integration.lark.auth.InternalTokenService;
import com.company.logicstic.integration.lark.auth.LarkAuthenticationFilter;
import com.company.logicstic.tenancy.TenantContext;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

/** Unexpected token processing errors must remain 5xx and stop the filter chain. */
class AuthenticationFailureContractTest {
    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    void invalidTokenAndSystemFailureHaveDifferentStatusesAndSharedIds() throws Exception {
        for (var failure : List.of(
                new MalformedJwtException("private-token-detail"),
                new IllegalStateException("private-server-detail"))) {
            var auth = mock(InternalTokenService.class);
            when(auth.validateInternalToken("fixture")).thenThrow(failure);
            var request = new MockHttpServletRequest();
            request.addHeader("Authorization", "Bearer fixture");
            var response = new MockHttpServletResponse();
            var chain = mock(FilterChain.class);
            new RequestIdFilter()
                    .doFilter(
                            request,
                            response,
                            (req, res) -> new LarkAuthenticationFilter(
                                            auth, mock(EmployeeIdentityService.class), false, null)
                                    .doFilter(req, res, chain));
            assertThat(response.getStatus()).isEqualTo(failure instanceof JwtException ? 401 : 500);
            assertThat(response.getContentAsString())
                    .contains(response.getHeader(RequestIds.HEADER))
                    .doesNotContain("private-");
            verifyNoInteractions(chain);
            assertThat(TenantContext.getTenantId()).isEmpty();
            assertThat(MDC.get("requestId")).isNull();
        }
    }

    @Test
    void rejectedTenantIsClearedEvenWhenWritingTheResponseFails() throws Exception {
        var auth = mock(InternalTokenService.class);
        var claims = Jwts.claims()
                .subject("user")
                .add("email", "user@example.test")
                .add("tenant", "other")
                .build();
        when(auth.validateInternalToken("fixture")).thenReturn(claims);
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer fixture");
        var response = mock(HttpServletResponse.class);
        when(response.getOutputStream()).thenThrow(new IOException("disconnected"));
        TenantContext.setTenantId("bound");
        assertThatThrownBy(() -> new LarkAuthenticationFilter(auth, mock(EmployeeIdentityService.class), false, null)
                        .doFilter(request, response, mock(FilterChain.class)))
                .isInstanceOf(IOException.class);
        assertThat(TenantContext.getTenantId()).isEmpty();
    }
}
