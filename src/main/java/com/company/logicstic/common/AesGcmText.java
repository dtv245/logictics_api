package com.company.logicstic.common;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES/GCM for secrets kept in the database, stored as {@code ENC:v1:} + Base64(iv + ciphertext). */
public final class AesGcmText {

    private static final String PREFIX = "ENC:v1:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AesGcmText() {}

    /** Reads a Base64 AES key; {@code keyName} only names the setting in the error. */
    public static SecretKey key(String base64Key, String keyName) {
        byte[] bytes = Base64.getDecoder().decode(base64Key.trim());
        if (bytes.length != 16 && bytes.length != 24 && bytes.length != 32) {
            throw new IllegalStateException(
                    keyName + " must decode to 16, 24, or 32 bytes (got " + bytes.length + " bytes)");
        }
        return new SecretKeySpec(bytes, "AES");
    }

    public static boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    public static String encrypt(SecretKey key, String plaintext) throws GeneralSecurityException {
        byte[] iv = new byte[IV_LENGTH_BYTES];
        RANDOM.nextBytes(iv);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
        byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        return PREFIX
                + Base64.getEncoder()
                        .encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                                .put(iv)
                                .put(encrypted)
                                .array());
    }

    public static String decrypt(SecretKey key, String value) throws GeneralSecurityException {
        ByteBuffer payload = ByteBuffer.wrap(Base64.getDecoder().decode(value.substring(PREFIX.length())));
        byte[] iv = new byte[IV_LENGTH_BYTES];
        payload.get(iv);
        byte[] encrypted = new byte[payload.remaining()];
        payload.get(encrypted);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }
}
