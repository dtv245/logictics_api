package com.company.logicstic.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;

class AesGcmTextTest {

    private static final SecretKey KEY = key((byte) 1);

    private static SecretKey key(byte fill) {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, fill);
        return AesGcmText.key(Base64.getEncoder().encodeToString(bytes), "TEST_KEY");
    }

    @Test
    void roundTripsWithAFreshIvEachTime() throws Exception {
        String first = AesGcmText.encrypt(KEY, "khóa bí mật");
        String second = AesGcmText.encrypt(KEY, "khóa bí mật");

        assertTrue(AesGcmText.isEncrypted(first));
        assertNotEquals(first, second);
        assertEquals("khóa bí mật", AesGcmText.decrypt(KEY, first));
    }

    /** Passwords saved before the code moved here must stay readable. */
    @Test
    void readsATextWrittenByTheFormerTenantCipher() throws Exception {
        assertEquals(
                "tenant-db-password",
                AesGcmText.decrypt(
                        AesGcmText.key("AAECAwQFBgcICQoLDA0ODw==", "TEST_KEY"),
                        "ENC:v1:kK3xMWgeGD7hOoPDMq+e7NqjyAJQMiStWZK4iGsGkG6dBECeFqUTTClTxJNDSg=="));
    }

    @Test
    void refusesAnotherKeyAndChangedText() throws Exception {
        String encrypted = AesGcmText.encrypt(KEY, "secret");

        assertThrows(GeneralSecurityException.class, () -> AesGcmText.decrypt(key((byte) 2), encrypted));
        assertFalse(AesGcmText.isEncrypted("secret"));
        assertFalse(AesGcmText.isEncrypted(null));
    }

    @Test
    void namesTheSettingWhenTheKeyHasAWrongLength() {
        String tooShort = Base64.getEncoder().encodeToString(new byte[5]);

        var failure = assertThrows(IllegalStateException.class, () -> AesGcmText.key(tooShort, "TEST_KEY"));
        assertTrue(failure.getMessage().startsWith("TEST_KEY must decode"));
    }
}
