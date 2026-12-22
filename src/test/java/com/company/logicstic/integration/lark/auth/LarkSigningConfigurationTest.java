package com.company.logicstic.integration.lark.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.repository.EmployeeRepository;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class LarkSigningConfigurationTest {
    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(LarkProperties.class)
    static class BoundSigningConfiguration {}

    @Test
    void actualStartupBindingRejectsEnabledAuthenticationWithoutAnExplicitKey() {
        new ApplicationContextRunner()
                .withUserConfiguration(BoundSigningConfiguration.class)
                .withPropertyValues("app.lark.enabled=true")
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @Test
    void actualStartupBindingAcceptsExplicitKeyOrDisabledAuthentication() {
        var runner = new ApplicationContextRunner().withUserConfiguration(BoundSigningConfiguration.class);
        runner.withPropertyValues(
                        "app.lark.enabled=true", "app.lark.jwt-secret=fixture-startup-key-with-more-than-32-bytes")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertTrue(context.getBean(LarkProperties.class).enabled());
                });
        runner.withPropertyValues("app.lark.enabled=false").run(context -> {
            assertNull(context.getStartupFailure());
            assertNull(context.getBean(LarkProperties.class).jwtSecret());
        });
    }

    private LarkProperties properties(boolean enabled, String key) {
        return new LarkProperties(
                enabled, null, null, null, null, key, null, Duration.ofHours(1), Duration.ofMinutes(10), null);
    }

    @Test
    void enabledAuthenticationRejectsAbsentShortAndKnownSharedKeys() {
        for (String key : new String[] {
            null,
            "",
            " ",
            "weak-key",
            "logistics-lark-default-secret-key-at-least-256-bits-long-change-in-production!",
            "your-secure-jwt-secret-key-at-least-256-bits"
        }) assertThrows(IllegalArgumentException.class, () -> properties(true, key));
    }

    @Test
    void distinctConfiguredKeysCannotVerifyEachOthersTokens() {
        var one = new LarkAuthService(
                properties(true, "fixture-key-one-with-more-than-32-bytes"),
                mock(LarkAuthClient.class),
                mock(EmployeeRepository.class),
                null,
                null,
                new InMemoryOAuthStateStore());
        var two = new LarkAuthService(
                properties(true, "fixture-key-two-with-more-than-32-bytes"),
                mock(LarkAuthClient.class),
                mock(EmployeeRepository.class),
                null,
                null,
                new InMemoryOAuthStateStore());
        String token =
                one.createInternalToken("subject", "fixture@example.test", "tenant", List.of("ADMIN"), "Fixture", null);
        assertEquals("subject", one.validateInternalToken(token).getSubject());
        assertThrows(JwtException.class, () -> two.validateInternalToken(token));
    }

    @Test
    void disabledAuthenticationNeedsNoSigningKeyAndCannotIssueOrVerifyTokens() {
        var service = new LarkAuthService(
                properties(false, null),
                mock(LarkAuthClient.class),
                mock(EmployeeRepository.class),
                null,
                null,
                new InMemoryOAuthStateStore());
        assertThrows(
                ApiException.class,
                () -> service.createInternalToken(
                        "subject", "fixture@example.test", "tenant", List.of("ADMIN"), "Fixture", null));
        assertThrows(ApiException.class, () -> service.validateInternalToken("token"));
        assertThrows(ApiException.class, () -> service.getAuthorizeUrl("/"));
    }
}
