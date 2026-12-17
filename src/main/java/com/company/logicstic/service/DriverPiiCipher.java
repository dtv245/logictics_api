package com.company.logicstic.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Driver PII storage helper. Application-level encryption has been removed: sensitive
 * driver values (license, national id, tax code, insurance and bank account numbers,
 * health-check conclusions) are stored as entered, and no key configuration is needed.
 *
 * <p>The {@code *Hmac} methods still produce the 64-character lookup fingerprint stored in
 * the {@code *_hmac} columns, now as an unkeyed SHA-256, so the existing unique indexes and
 * duplicate checks keep working. The encrypt/decrypt method names are kept for the callers.
 */
@Service
public class DriverPiiCipher {

    public String encryptLicenseNumber(String plaintext, UUID employeeId, String country) {
        return encryptSensitiveValue(plaintext == null ? null : plaintext.trim(), employeeId,
                "license-number:" + normalizedCountry(country));
    }

    public String decryptLicenseNumber(String value, UUID employeeId, String country) {
        return value;
    }

    /** Returns the value to store; values are no longer encrypted. */
    public String encryptSensitiveValue(String plaintext, UUID employeeId, String fieldContext) {
        if (!StringUtils.hasText(plaintext)) throw new IllegalArgumentException("Sensitive value is required");
        return plaintext;
    }

    /** Returns the stored value unchanged; values are no longer encrypted. */
    public String decryptSensitiveValue(String value, UUID employeeId, String fieldContext) {
        return value;
    }

    public String licenseNumberHmac(String value, UUID employeeId, String country) {
        if (!StringUtils.hasText(value)) throw new IllegalArgumentException("Driver license number is required");
        return sha256Hex(employeeId + ":" + normalizedCountry(country) + ":" + normalizeLicenseNumber(value));
    }

    /** Stable tenant-wide fingerprint for sensitive identifiers with a UNIQUE constraint. */
    public String sensitiveValueHmac(String value, String fieldContext) {
        if (!StringUtils.hasText(value)) throw new IllegalArgumentException("Sensitive identifier is required");
        if (!StringUtils.hasText(fieldContext) || !fieldContext.matches("[a-z0-9._-]{1,64}"))
            throw new IllegalArgumentException("Sensitive identifier context is invalid");
        String normalized = value.trim().replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
        return sha256Hex("driver-pii-index:v1:" + fieldContext + ":" + normalized);
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", impossible);
        }
    }

    private static String normalizedCountry(String country) {
        return StringUtils.hasText(country) ? country.trim().toUpperCase(Locale.ROOT) : "VN";
    }

    private static String normalizeLicenseNumber(String value) {
        return value.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }
}
