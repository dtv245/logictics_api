package com.company.logicstic.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The expected hashes were computed outside this code base. If one of them stops matching,
 * the rows already stored can no longer be recognised as duplicates.
 */
class DriverIdentifierFingerprintTest {
    private static final UUID DRIVER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @ParameterizedTest
    @CsvSource({
        "AB1234, VN, 3b750a004c0d5b5e19077d54cf8cdd5b6cff2cc95d2e0cfd0856f894909239d2",
        "790123456789, US, e93dacb20836b693328ce4be41724f0c64b3591ff35a512c00e1d784f5b96339"
    })
    void licenseFingerprintNeverChanges(String number, String country, String expected) {
        assertEquals(expected, DriverIdentifierFingerprint.license(number, DRIVER, country));
    }

    @ParameterizedTest
    @CsvSource({
        "driver-national-id, 079123456789, 7b5d341ee4a7a8cc006d89000e5553669e0f333a256cc4f0f6fae1e2e61b7cae",
        "driver-personal-tax-code, 8012345678, 60faff8da380dcecbaab12a4736114546127c17f2f8223ee5d01da941b02d8fb",
        "driver-dependent-national-id, 079123456789, 7291d446c2c5b605fcb9cda6720c3dfc70b0db84604e743e7a128ece3632e4c1",
        "driver-dependent-tax-code, 8012345678, d4de1a2974bfa6465d65c439ce3e4c378808c2c0b75ca3211a58aab6462024a4",
        "driver-social-insurance-number, 7912345678, 598b0959ad32beff377ef0097a0abf0211b14393dd882ee4eb837dbc08fd58dd",
        "driver-health-insurance-card, DN4797912345678, 362e22437cb1f1e23de5be480146dd5627aca1d6ce44a5af0121f4adad49016e",
        "driver-bank-account-number, 0123456789, bb0087d8c38758e87015b065c379b8362b3e760c318f2ac970a1f7d51448d294"
    })
    void identifierFingerprintNeverChanges(String kind, String value, String expected) {
        assertEquals(expected, DriverIdentifierFingerprint.identifier(value, kind));
    }

    @Test
    void licenseIgnoresCaseAndSpacesDefaultsToVietnamAndIsScopedToTheDriver() {
        String expected = DriverIdentifierFingerprint.license("AB1234", DRIVER, "VN");
        assertEquals(expected, DriverIdentifierFingerprint.license(" ab 1234 ", DRIVER, " vn "));
        assertEquals(expected, DriverIdentifierFingerprint.license("AB1234", DRIVER, null));
        assertEquals(expected, DriverIdentifierFingerprint.license("AB1234", DRIVER, " "));
        assertNotEquals(expected, DriverIdentifierFingerprint.license("AB1234", DRIVER, "US"));
        assertNotEquals(expected, DriverIdentifierFingerprint.license("AB-1234", DRIVER, "VN"));
        assertNotEquals(expected, DriverIdentifierFingerprint.license("AB1234", UUID.randomUUID(), "VN"));
    }

    @Test
    void identifierIgnoresCaseSpacesAndDashesButKeepsKindsApart() {
        String expected = DriverIdentifierFingerprint.identifier("DN4797912345678", "driver-health-insurance-card");
        assertEquals(
                expected,
                DriverIdentifierFingerprint.identifier(" dn 479-791 2345678", "driver-health-insurance-card"));
        assertNotEquals(
                expected, DriverIdentifierFingerprint.identifier("DN4797912345678", "driver-bank-account-number"));
    }

    @Test
    void rejectsBlankValues() {
        for (String blank : new String[] {null, "", " \t"}) {
            assertThrows(
                    IllegalArgumentException.class, () -> DriverIdentifierFingerprint.license(blank, DRIVER, "VN"));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> DriverIdentifierFingerprint.identifier(blank, "driver-national-id"));
        }
    }
}
