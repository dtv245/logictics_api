package com.company.logicstic.integration.lark.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.logicstic.integration.lark.config.LarkProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InternalTokenServiceTest {
    private final LarkProperties properties = new LarkProperties(
            true,
            "cli_test_123",
            "sec_test_secret",
            "http://localhost:5173/auth/callback",
            "https://open.larksuite.com",
            "my-super-secret-jwt-key-with-more-than-256-bits-length!",
            "https://open.larksuite.com",
            Duration.ofHours(8),
            Duration.ofMinutes(15),
            "test-tenant");
    private final InternalTokenService tokens = new InternalTokenService(properties);

    @Test
    void issuedJwtContainsConfiguredIssuerAndExpiration() {
        String token = tokens.createInternalToken(
                "subject",
                "employee@company.test",
                "test-tenant",
                List.of("DISPATCHER"),
                "Employee",
                UUID.randomUUID());

        Claims claims = tokens.validateInternalToken(token);

        assertThat(claims.getIssuer()).isEqualTo(properties.jwtIssuer());
        assertThat(claims.getExpiration()).isNotNull();
    }

    @Test
    void jwtWithWrongIssuerIsRejected() {
        assertThatThrownBy(() -> tokens.validateInternalToken(signedJwt("https://attacker.example", true, null)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void jwtWithMissingIssuerIsRejected() {
        assertThatThrownBy(() -> tokens.validateInternalToken(signedJwt(null, true, null)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void jwtWithoutExpirationIsRejected() {
        assertThatThrownBy(() -> tokens.validateInternalToken(signedJwt(properties.jwtIssuer(), false, null)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredJwtIsRejected() {
        assertThatThrownBy(() -> tokens.validateInternalToken(signedJwt(
                        properties.jwtIssuer(), true, Date.from(Instant.now().minusSeconds(60)))))
                .isInstanceOf(JwtException.class);
    }

    private String signedJwt(String issuer, boolean includeExpiration, Date expiration) {
        var builder = Jwts.builder().subject("subject");
        if (issuer != null) {
            builder.issuer(issuer);
        }
        if (includeExpiration) {
            builder.expiration(expiration == null ? Date.from(Instant.now().plusSeconds(300)) : expiration);
        }
        return builder.signWith(Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
