package com.company.logicstic.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * SHA-256 fingerprints stored in the {@code *_hmac} columns to detect duplicates.
 * Changing the text that is hashed breaks the unique indexes for rows already stored.
 */
public final class DriverIdentifierFingerprint {
    private DriverIdentifierFingerprint() {}

    /** A licence number is unique per driver and issuing country; the country defaults to VN. */
    public static String license(String licenseNumber, UUID employeeId, String country) {
        requireText(licenseNumber, "Driver license number is required");
        String issuingCountry =
                country == null || country.isBlank() ? "VN" : country.trim().toUpperCase(Locale.ROOT);
        String normalized = licenseNumber.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        return sha256Hex(employeeId + ":" + issuingCountry + ":" + normalized);
    }

    /** {@code kind} keeps equal numbers of different identifier types apart. */
    public static String identifier(String value, String kind) {
        requireText(value, "Sensitive identifier is required");
        String normalized = value.trim().replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
        return sha256Hex("driver-pii-index:v1:" + kind + ":" + normalized);
    }

    private static void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", impossible);
        }
    }
}
