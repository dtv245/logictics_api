package com.company.logicstic.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.event.LoadChangedInternalEvent;
import com.company.logicstic.ai.event.LoadEventDebouncer;
import com.company.logicstic.integration.lark.auth.EmployeeIdentityService;
import com.company.logicstic.integration.lark.auth.InternalTokenService;
import com.company.logicstic.integration.lark.auth.LarkAuthenticationFilter;
import com.company.logicstic.integration.lark.config.LarkProperties;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

/** BUG-02, BUG-03 and BUG-04: one default tenant, and a bound tenant on every path that touches tenant data. */
class TenantScopeRegressionTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private static LarkProperties lark(String defaultTenant) {
        return new LarkProperties(
                false,
                "",
                "",
                "",
                "https://open.larksuite.com",
                null,
                "https://open.larksuite.com",
                Duration.ofHours(8),
                Duration.ofMinutes(15),
                defaultTenant);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<TenantDataSourceService> provider(TenantDataSourceService service) {
        ObjectProvider<TenantDataSourceService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        return provider;
    }

    // ── BUG-02 ────────────────────────────────────────────────────────────────

    @Test
    void currentTenantOrDefaultUsesBoundTenantThenConfiguredDefault() {
        LarkProperties properties = lark("acme");
        assertThat(properties.currentTenantOrDefault()).isEqualTo("acme");
        TenantContext.setTenantId("bound");
        assertThat(properties.currentTenantOrDefault()).isEqualTo("bound");
        TenantContext.clear();
        assertThat(lark(null).currentTenantOrDefault()).isEqualTo(LarkProperties.DEFAULT_TENANT_ID);
    }

    // ── BUG-03 ────────────────────────────────────────────────────────────────

    @Test
    void debouncedDispatchPublishesInsideTheEventTenantAndRestoresTheThread() {
        List<Optional<String>> seen = new ArrayList<>();
        ApplicationEventPublisher publisher = event -> {
            if (event instanceof LoadChangedInternalEvent) seen.add(TenantContext.getTenantId());
        };
        TenantDataSourceService service = mock(TenantDataSourceService.class);
        var debouncer = new LoadEventDebouncer(aiProperties(), publisher, true, provider(service));
        UUID loadId = UUID.randomUUID();

        debouncer.onEvent(loadId, "acme", "LARK_BASE", Set.of("status"));
        debouncer.flush(loadId);

        assertThat(seen).containsExactly(Optional.of("acme"));
        verify(service).ensureTenantDataSource("acme");
        assertThat(TenantContext.getTenantId()).isEmpty();
    }

    @Test
    void debouncedDispatchKeepsTheCallersTenant() {
        List<Optional<String>> seen = new ArrayList<>();
        ApplicationEventPublisher publisher = event -> seen.add(TenantContext.getTenantId());
        var debouncer = new LoadEventDebouncer(aiProperties(), publisher, false, null);
        UUID loadId = UUID.randomUUID();
        TenantContext.setTenantId("acme");

        debouncer.onEvent(loadId, "acme", "TMS", Set.of("status"));
        debouncer.flush(loadId);

        assertThat(seen).containsExactly(Optional.of("acme"));
        assertThat(TenantContext.getTenantId()).contains("acme");
    }

    private static AiProperties aiProperties() {
        // Long debounce: the test drives dispatch through flush() on its own thread.
        return new AiProperties(true, true, false, 3600, 5, 3, "Anthropic", "claude-haiku-4-5", "", "", 4096, 15);
    }

    // ── BUG-04 ────────────────────────────────────────────────────────────────

    private final EmployeeIdentityService identities = mock(EmployeeIdentityService.class);

    private static InternalTokenService tokensFor(String tenant) {
        InternalTokenService tokens = mock(InternalTokenService.class);
        var claims = Jwts.claims()
                .subject("user")
                .add("email", "user@example.test")
                .add("tenant", tenant)
                .add("roles", List.of("ADMIN"))
                .build();
        when(tokens.validateInternalToken("fixture")).thenReturn(claims);
        return tokens;
    }

    private static MockHttpServletResponse run(LarkAuthenticationFilter filter, FilterChain chain) throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer fixture");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void filterRegistersTheTenantDataSourceBeforeRevalidatingTheIdentity() throws Exception {
        InternalTokenService tokens = tokensFor("acme");
        TenantDataSourceService service = mock(TenantDataSourceService.class);
        FilterChain chain = mock(FilterChain.class);

        var response = run(new LarkAuthenticationFilter(tokens, identities, true, provider(service)), chain);

        assertThat(response.getStatus()).isEqualTo(200);
        InOrder order = inOrder(service, identities);
        order.verify(service).ensureTenantDataSource("acme");
        order.verify(identities).validateCurrentIdentity(any(), anyList());
        verify(chain).doFilter(any(), any());
    }

    @Test
    void inactiveTenantIs403AndUnavailableTenantIs503NotA500() throws Exception {
        for (var failure : List.<RuntimeException>of(
                new IllegalArgumentException("inactive"), new IllegalStateException("pool limit"))) {
            InternalTokenService tokens = tokensFor("acme");
            TenantDataSourceService service = mock(TenantDataSourceService.class);
            doThrow(failure).when(service).ensureTenantDataSource("acme");
            FilterChain chain = mock(FilterChain.class);

            var response = run(new LarkAuthenticationFilter(tokens, identities, true, provider(service)), chain);

            if (failure instanceof IllegalArgumentException) {
                assertThat(response.getStatus()).isEqualTo(403);
                assertThat(response.getContentAsString()).contains("INVALID_TENANT_CONTEXT");
            } else {
                assertThat(response.getStatus()).isEqualTo(503);
                assertThat(response.getContentAsString()).contains("TENANT_UNAVAILABLE");
            }
            verify(identities, never()).validateCurrentIdentity(any(), anyList());
            verifyNoInteractions(chain);
            assertThat(TenantContext.getTenantId()).isEmpty();
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        }
    }

    @Test
    void singleTenantModeDoesNotNeedTheTenantDataSourceService() throws Exception {
        InternalTokenService tokens = tokensFor("acme");
        FilterChain chain = mock(FilterChain.class);

        var response = run(new LarkAuthenticationFilter(tokens, identities, false, null), chain);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(identities).validateCurrentIdentity(any(), anyList());
    }
}
