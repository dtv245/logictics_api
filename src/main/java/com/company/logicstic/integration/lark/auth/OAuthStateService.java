package com.company.logicstic.integration.lark.auth;

import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** The signed, single-use state of a Lark login. It carries the page to open after the login. */
@Component
@RequiredArgsConstructor
public class OAuthStateService {
    private static final Logger log = LoggerFactory.getLogger(OAuthStateService.class);
    private static final String HMAC_SHA256 = "HmacSHA256";

    private final LarkProperties properties;
    private final OAuthStateStore stateStore;

    public String createState(String returnTo) {
        long now = System.currentTimeMillis();
        stateStore.purge(now);
        String data = UUID.randomUUID() + ":" + now + ":" + encode(requireLocalPath(returnTo));
        return encode(data + ":" + sign(data));
    }

    /** Accepts a state once and returns the page to open after the login. */
    public String validateState(String state) {
        return validateStateAt(state, System.currentTimeMillis());
    }

    String validateStateAt(String state, long nowMillis) {
        if (!StringUtils.hasText(state)) {
            throw badRequest("Missing state parameter");
        }
        try {
            String[] parts = decode(state.trim()).split(":", 4);
            if (parts.length != 4) {
                throw badRequest("Malformed state parameter");
            }
            String nonce = parts[0];
            long timestamp = Long.parseLong(parts[1]);
            String encodedReturnTo = parts[2];
            String expectedSignature = sign(nonce + ":" + timestamp + ":" + encodedReturnTo);
            if (!MessageDigest.isEqual(
                    parts[3].getBytes(StandardCharsets.UTF_8), expectedSignature.getBytes(StandardCharsets.UTF_8))) {
                throw badRequest("Invalid state signature");
            }
            long elapsed = nowMillis - timestamp;
            long ttl = properties.stateTtl().toMillis();
            if (elapsed < 0 || elapsed > ttl) {
                throw badRequest("State parameter has expired");
            }
            String returnTo = requireLocalPath(decode(encodedReturnTo));
            if (!stateStore.consume(nonce, timestamp + ttl, nowMillis)) {
                throw badRequest("State parameter has already been used");
            }
            return returnTo;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("State parameter validation failed: {}", ex.getMessage());
            throw badRequest("Invalid state parameter");
        }
    }

    private String sign(String data) {
        properties.requireEnabled();
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC", ex);
        }
    }

    /** A return page outside this application would turn the login into an open redirect. */
    private static String requireLocalPath(String returnTo) {
        if (!StringUtils.hasText(returnTo)) {
            return "/";
        }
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
            throw badRequest("returnTo must be a local application path");
        }
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }
}
