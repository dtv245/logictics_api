package com.company.logicstic.integration.lark.auth;

import com.company.logicstic.integration.lark.config.LarkProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

/** The signed token this application issues after a Lark login and reads back on every request. */
@Component
public class InternalTokenService {
    private final LarkProperties properties;
    private final SecretKey signingKey;

    public InternalTokenService(LarkProperties properties) {
        this.properties = properties;
        // LarkProperties refuses to start with an enabled login and a short or missing key.
        this.signingKey = properties.enabled()
                ? Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8))
                : null;
    }

    public String createInternalToken(
            String subject, String email, String tenantId, List<String> roles, String displayName, UUID employeeId) {
        properties.requireEnabled();
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .issuer(properties.jwtIssuer())
                .subject(subject)
                .claim("email", email)
                .claim("tenant", tenantId)
                .claim("roles", roles)
                .claim("name", displayName)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.jwtTtl())));
        if (employeeId != null) {
            builder.claim("employee_id", employeeId.toString());
        }
        return builder.signWith(signingKey).compact();
    }

    public Claims validateInternalToken(String token) {
        properties.requireEnabled();
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(properties.jwtIssuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (claims.getExpiration() == null) {
            throw new MalformedJwtException("JWT expiration is required");
        }
        return claims;
    }
}
