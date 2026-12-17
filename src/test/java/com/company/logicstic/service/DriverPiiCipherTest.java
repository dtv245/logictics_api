package com.company.logicstic.service;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DriverPiiCipherTest {
    private final DriverPiiCipher cipher = new DriverPiiCipher();

    @Test
    void storesValuesAsEnteredWithoutAnyKeyConfiguration() {
        UUID employee = UUID.randomUUID();
        assertEquals("ab 1234", cipher.encryptLicenseNumber("  ab 1234 ", employee, "vn"));
        assertEquals("ab 1234", cipher.decryptLicenseNumber("ab 1234", employee, "VN"));
        assertEquals("FIT", cipher.encryptSensitiveValue("FIT", employee, "health-check-conclusion"));
        assertEquals("FIT", cipher.decryptSensitiveValue("FIT", employee, "health-check-conclusion"));
        assertNull(cipher.decryptSensitiveValue(null, employee, "health-check-conclusion"));
    }

    @Test
    void rejectsBlankValues() {
        UUID employee = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> cipher.encryptSensitiveValue(" ", employee, "ctx"));
        assertThrows(IllegalArgumentException.class, () -> cipher.licenseNumberHmac(" ", employee, "VN"));
        assertThrows(IllegalArgumentException.class, () -> cipher.sensitiveValueHmac(" ", "driver-national-id"));
    }

    @Test
    void licenseFingerprintNormalizesCaseAndWhitespaceButIsScopedToDriver() {
        UUID employee = UUID.randomUUID();
        assertEquals(cipher.licenseNumberHmac("ab 1234", employee, "vn"),
                cipher.licenseNumberHmac("AB1234", employee, "VN"));
        assertNotEquals(cipher.licenseNumberHmac("AB1234", employee, "VN"),
                cipher.licenseNumberHmac("AB1234", UUID.randomUUID(), "VN"));
        assertEquals(64, cipher.licenseNumberHmac("AB1234", employee, "VN").length());
    }

    @Test
    void licenseFingerprintIsSha256OfDocumentedInput() throws Exception {
        UUID employee = UUID.fromString("00000000-0000-0000-0000-000000000001");
        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((employee + ":VN:AB1234").getBytes(StandardCharsets.UTF_8)));
        assertEquals(expected, cipher.licenseNumberHmac(" ab 1234 ", employee, null));
    }

    @Test
    void sensitiveIdentifierFingerprintNormalizesFormattingAndSeparatesIdentifierTypes() {
        assertEquals(cipher.sensitiveValueHmac("123-456 789", "driver-national-id"),
                cipher.sensitiveValueHmac("123456789", "driver-national-id"));
        assertNotEquals(cipher.sensitiveValueHmac("123456789", "driver-national-id"),
                cipher.sensitiveValueHmac("123456789", "driver-personal-tax-code"));
        assertThrows(IllegalArgumentException.class, () -> cipher.sensitiveValueHmac("1", "Bad Context"));
    }
}
