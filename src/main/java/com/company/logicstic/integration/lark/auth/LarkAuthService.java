package com.company.logicstic.integration.lark.auth;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.LarkUserMapping;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LarkUserMappingRepository;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantDataSourceService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class LarkAuthService {

    private static final Logger log = LoggerFactory.getLogger(LarkAuthService.class);
    private static final String HMAC_SHA256 = "HmacSHA256";

    private final LarkProperties properties;
    private final LarkAuthClient authClient;
    private final EmployeeRepository employeeRepository;
    private final LarkUserMappingRepository larkUserMappingRepository;
    private final byte[] secretKeyBytes;
    private final SecretKey jwtSecretKey;
    private final ObjectProvider<TenantDataSourceService> tenantDataSources;
    private final OAuthStateStore stateStore;

    public LarkAuthService(
            LarkProperties properties, LarkAuthClient authClient, EmployeeRepository employeeRepository) {
        this(properties, authClient, employeeRepository, null, null, null);
    }

    public LarkAuthService(
            LarkProperties properties,
            LarkAuthClient authClient,
            EmployeeRepository employeeRepository,
            LarkUserMappingRepository larkUserMappingRepository) {
        this(properties, authClient, employeeRepository, larkUserMappingRepository, null, null);
    }

    public LarkAuthService(
            LarkProperties properties,
            LarkAuthClient authClient,
            EmployeeRepository employeeRepository,
            ObjectProvider<TenantDataSourceService> tenantDataSources) {
        this(properties, authClient, employeeRepository, null, tenantDataSources, null);
    }

    public LarkAuthService(
            LarkProperties properties,
            LarkAuthClient authClient,
            EmployeeRepository employeeRepository,
            LarkUserMappingRepository larkUserMappingRepository,
            ObjectProvider<TenantDataSourceService> tenantDataSources) {
        this(properties, authClient, employeeRepository, larkUserMappingRepository, tenantDataSources, null);
    }

    @Autowired
    public LarkAuthService(
            LarkProperties properties,
            LarkAuthClient authClient,
            @Autowired(required = false) EmployeeRepository employeeRepository,
            @Autowired(required = false) LarkUserMappingRepository larkUserMappingRepository,
            ObjectProvider<TenantDataSourceService> tenantDataSources,
            ObjectProvider<OAuthStateStore> stateStoreProvider) {
        this.properties = properties;
        this.authClient = authClient;
        this.employeeRepository = employeeRepository;
        this.larkUserMappingRepository = larkUserMappingRepository;
        this.tenantDataSources = tenantDataSources;
        OAuthStateStore configuredStore = stateStoreProvider == null ? null : stateStoreProvider.getIfAvailable();
        this.stateStore = configuredStore == null ? new InMemoryOAuthStateStore() : configuredStore;
        this.secretKeyBytes = properties.enabled() ? deriveKeyBytes(properties.jwtSecret()) : null;
        this.jwtSecretKey = properties.enabled() ? Keys.hmacShaKeyFor(this.secretKeyBytes) : null;
    }

    private byte[] deriveKeyBytes(String rawSecret) {
        byte[] raw = rawSecret.getBytes(StandardCharsets.UTF_8);
        if (raw.length < 32) throw new IllegalArgumentException("Signing key must contain at least 32 UTF-8 bytes");
        return raw;
    }

    public String createState(String returnTo) {
        long now = System.currentTimeMillis();
        stateStore().purge(now);
        String nonce = UUID.randomUUID().toString();
        long timestamp = now;
        String safeReturnTo = validateReturnTo(returnTo);
        String encodedReturnTo =
                Base64.getUrlEncoder().withoutPadding().encodeToString(safeReturnTo.getBytes(StandardCharsets.UTF_8));

        String data = nonce + ":" + timestamp + ":" + encodedReturnTo;
        String signature = computeHmac(data);
        String rawState = data + ":" + signature;

        return Base64.getUrlEncoder().withoutPadding().encodeToString(rawState.getBytes(StandardCharsets.UTF_8));
    }

    public String validateState(String state) {
        return validateStateAt(state, System.currentTimeMillis());
    }

    String validateStateAt(String state, long nowMillis) {
        if (!StringUtils.hasText(state)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Missing state parameter");
        }

        try {
            String rawState = new String(Base64.getUrlDecoder().decode(state.trim()), StandardCharsets.UTF_8);
            String[] parts = rawState.split(":", 4);
            if (parts.length != 4) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed state parameter");
            }

            String nonce = parts[0];
            long timestamp = Long.parseLong(parts[1]);
            String encodedReturnTo = parts[2];
            String providedSignature = parts[3];

            String data = nonce + ":" + timestamp + ":" + encodedReturnTo;
            String expectedSignature = computeHmac(data);
            if (!MessageDigest.isEqual(
                    providedSignature.getBytes(StandardCharsets.UTF_8),
                    expectedSignature.getBytes(StandardCharsets.UTF_8))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Invalid state signature");
            }

            long elapsed = nowMillis - timestamp;
            if (elapsed < 0 || elapsed > properties.stateTtl().toMillis()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "State parameter has expired");
            }

            byte[] decodedBytes = Base64.getUrlDecoder().decode(encodedReturnTo);
            String validatedReturnTo = validateReturnTo(new String(decodedBytes, StandardCharsets.UTF_8));
            if (!stateStore().consume(nonce, timestamp + properties.stateTtl().toMillis(), nowMillis)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "State parameter has already been used");
            }
            return validatedReturnTo;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("State parameter validation failed: {}", ex.getMessage());
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Invalid state parameter");
        }
    }

    public String getAuthorizeUrl(String returnTo) {
        String state = createState(validateReturnTo(returnTo));
        return authClient.buildAuthorizeUrl(state, properties.redirectUri());
    }

    public LarkLoginResult handleCallback(
            String code, String state, String error, String errorDescription, String requestedReturnTo) {
        requireEnabled();
        String validatedReturnTo = validateState(state);
        if (StringUtils.hasText(error)) {
            String desc = StringUtils.hasText(errorDescription) ? ": " + errorDescription : "";
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Lark login cancelled or rejected (" + error + desc + ")");
        }

        if (!StringUtils.hasText(code)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Authorization code is required");
        }

        String tenantId = resolveLoginTenant();

        LarkTokenResponse tokenResponse = authClient.exchangeCodeForToken(code, properties.redirectUri());
        LarkUserResponse larkUser = authClient.extractUser(tokenResponse);

        Optional<String> previousTenant = TenantContext.getTenantId();
        Employee employee;
        try {
            TenantContext.setTenantId(tenantId);
            employee = resolveEmployee(larkUser);
        } finally {
            previousTenant.ifPresentOrElse(TenantContext::setTenantId, TenantContext::clear);
        }

        String roleName = employee.getRole() != null
                        && StringUtils.hasText(employee.getRole().getName())
                ? employee.getRole().getName().toUpperCase(Locale.ROOT)
                : "EMPLOYEE";
        String displayName = StringUtils.hasText(larkUser.displayName())
                ? larkUser.displayName()
                : (employee.getFirstName() + " " + employee.getLastName()).trim();
        String subject =
                StringUtils.hasText(larkUser.openId()) ? larkUser.openId().trim() : "lark:" + employee.getId();
        String resolvedEmail = StringUtils.hasText(employee.getEmail())
                ? employee.getEmail().trim().toLowerCase(Locale.ROOT)
                : (StringUtils.hasText(larkUser.effectiveEmail())
                        ? larkUser.effectiveEmail().trim().toLowerCase(Locale.ROOT)
                        : "");

        String internalJwt =
                createInternalToken(subject, resolvedEmail, tenantId, List.of(roleName), displayName, employee.getId());

        // Redirect destinations are part of the signed state. Never trust a
        // separately supplied callback value to override that destination.
        String finalReturnTo = StringUtils.hasText(validatedReturnTo) ? validatedReturnTo : "/";

        return new LarkLoginResult(
                internalJwt,
                "Bearer",
                properties.jwtTtl().toSeconds(),
                subject,
                resolvedEmail,
                tenantId,
                List.of(roleName),
                finalReturnTo,
                displayName,
                employee.getId());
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
        if (!StringUtils.hasText(rawEmployeeId) || employeeRepository == null) {
            return;
        }
        final UUID employeeId;
        try {
            employeeId = UUID.fromString(rawEmployeeId.trim());
        } catch (IllegalArgumentException invalid) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "IDENTITY_EMPLOYEE_INVALID", "Authenticated employee claim is invalid");
        }
        Employee employee = employeeRepository.findByIdWithRole(employeeId).orElse(null);
        if (employee == null) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "IDENTITY_EMPLOYEE_NOT_FOUND", "Authenticated employee no longer exists");
        }
        if (!"ACTIVE".equalsIgnoreCase(employee.getStatus())) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "IDENTITY_EMPLOYEE_INACTIVE", "Authenticated employee is not active");
        }
        String email = claims.get("email", String.class);
        if (StringUtils.hasText(email)
                && StringUtils.hasText(employee.getEmail())
                && !employee.getEmail().trim().equalsIgnoreCase(email.trim())) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "IDENTITY_EMPLOYEE_CHANGED",
                    "Authenticated employee identity no longer matches");
        }
        if (employee.getRole() != null && StringUtils.hasText(employee.getRole().getName())) {
            String currentRole = employee.getRole().getName().trim().toUpperCase(Locale.ROOT);
            boolean stillGranted = tokenRoles != null
                    && tokenRoles.stream()
                            .filter(StringUtils::hasText)
                            .map(role -> role.trim().toUpperCase(Locale.ROOT))
                            .map(role -> role.startsWith("ROLE_") ? role.substring("ROLE_".length()) : role)
                            .anyMatch(currentRole::equals);
            if (!stillGranted) {
                throw new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        "IDENTITY_ROLE_CHANGED",
                        "Authenticated employee permissions have changed; sign in again");
            }
        }
    }

    private Employee resolveEmployee(LarkUserResponse larkUser) {
        if (larkUser == null || larkUserMappingRepository == null) {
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
        List<LarkUserMapping> emailMappings = larkUserMappingRepository.findAllByEmailWithEmployee(normalizedEmail);
        if (emailMappings == null || emailMappings.size() != 1) {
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

    private Employee bindFirstOpenId(
            LarkUserMapping mapping, LarkUserResponse larkUser, Employee employee, String email) {
        String openId = normalizeIdentifier(larkUser.openId());
        String unionId = normalizeIdentifier(larkUser.unionId());
        String larkUserId = normalizeIdentifier(larkUser.userId());
        if (!StringUtils.hasText(openId)) {
            throw employeeNotLinked();
        }
        if (StringUtils.hasText(mapping.getOpenId())
                && !openId.equals(mapping.getOpenId().trim())) {
            throw employeeNotLinked();
        }
        if (StringUtils.hasText(mapping.getUnionId())
                && StringUtils.hasText(unionId)
                && !unionId.equals(mapping.getUnionId().trim())) {
            throw employeeNotLinked();
        }
        if (StringUtils.hasText(mapping.getLarkUserId())
                && StringUtils.hasText(larkUserId)
                && !larkUserId.equals(mapping.getLarkUserId().trim())) {
            throw employeeNotLinked();
        }

        try {
            int updated = larkUserMappingRepository.bindFirstOpenIdIfMissing(
                    mapping.getId(), openId, unionId, larkUserId, email);
            if (updated == 1) {
                return employee;
            }
        } catch (DataIntegrityViolationException conflict) {
            log.info("Concurrent Lark identity binding detected");
        }

        return requireSameEmployeeMapping(larkUser, employee);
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

    private Employee requireLoginEmployee(LarkUserMapping mapping) {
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

    private ApiException employeeNotLinked() {
        return new ApiException(
                HttpStatus.FORBIDDEN, "LARK_EMPLOYEE_NOT_LINKED", "No active employee is linked to this Lark account");
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeIdentifier(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private Optional<LarkUserMapping> findExistingMapping(LarkUserResponse larkUser) {
        if (larkUserMappingRepository == null || larkUser == null) {
            return Optional.empty();
        }
        if (StringUtils.hasText(larkUser.openId())) {
            Optional<LarkUserMapping> byOpenId = larkUserMappingRepository.findByOpenIdWithEmployee(
                    larkUser.openId().trim());
            if (byOpenId.isPresent()) {
                return byOpenId;
            }
        }
        if (StringUtils.hasText(larkUser.unionId())) {
            Optional<LarkUserMapping> byUnionId = larkUserMappingRepository.findByUnionIdWithEmployee(
                    larkUser.unionId().trim());
            if (byUnionId.isPresent()) {
                return byUnionId;
            }
        }
        return Optional.empty();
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
        TenantDataSourceService dataSources = tenantDataSources == null ? null : tenantDataSources.getIfAvailable();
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

    public String createInternalToken(
            String subject, String email, String tenantId, List<String> roles, String displayName, UUID employeeId) {
        requireEnabled();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(properties.jwtTtl());

        var builder = Jwts.builder()
                .issuer(properties.jwtIssuer())
                .subject(subject)
                .claim("email", email)
                .claim("tenant", tenantId)
                .claim("roles", roles)
                .claim("name", displayName)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt));

        if (employeeId != null) {
            builder.claim("employee_id", employeeId.toString());
        }

        return builder.signWith(jwtSecretKey).compact();
    }

    public Claims validateInternalToken(String token) {
        requireEnabled();
        Claims claims = Jwts.parser()
                .verifyWith(jwtSecretKey)
                .requireIssuer(properties.jwtIssuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (claims.getExpiration() == null) {
            throw new MalformedJwtException("JWT expiration is required");
        }
        return claims;
    }

    private String computeHmac(String data) {
        requireEnabled();
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secretKeyBytes, HMAC_SHA256));
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC", ex);
        }
    }

    private OAuthStateStore stateStore() {
        return stateStore;
    }

    private String validateReturnTo(String returnTo) {
        if (!StringUtils.hasText(returnTo)) return "/";
        String candidate = returnTo.trim();
        try {
            if (!candidate.startsWith("/") || candidate.startsWith("//") || candidate.contains("\\")) {
                throw new IllegalArgumentException("Not a local path");
            }
            URI uri = URI.create(candidate);
            if (uri.isAbsolute()
                    || uri.getRawAuthority() != null
                    || uri.getRawPath() == null
                    || !uri.getRawPath().startsWith("/")) {
                throw new IllegalArgumentException("Not a local path");
            }
            String decodedPath = uri.getRawPath();
            for (int pass = 0; pass < 3; pass++) {
                decodedPath = URLDecoder.decode(decodedPath.replace("+", "%2B"), StandardCharsets.UTF_8);
                if (decodedPath.contains("\\") || decodedPath.startsWith("//")) {
                    throw new IllegalArgumentException("Not a local path");
                }
            }
            return candidate;
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "returnTo must be a local application path");
        }
    }

    private void requireEnabled() {
        if (!properties.enabled())
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LARK_DISABLED", "Lark authentication is disabled");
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
