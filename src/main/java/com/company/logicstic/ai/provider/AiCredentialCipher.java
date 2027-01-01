package com.company.logicstic.ai.provider;

import com.company.logicstic.common.AesGcmText;
import com.company.logicstic.exception.ApiException;
import java.security.GeneralSecurityException;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Encrypts the AI keys companies enter. Without an encryption key on the server no key can be saved. */
@Component
public class AiCredentialCipher {

    private final SecretKey key;

    public AiCredentialCipher(@Value("${app.ai.credentials-encryption-key:}") String base64Key) {
        this.key = base64Key.isBlank() ? null : AesGcmText.key(base64Key, "AI_CREDENTIALS_ENCRYPTION_KEY");
    }

    public boolean isConfigured() {
        return key != null;
    }

    public String encrypt(String apiKey) {
        if (key == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_KEY_STORAGE_NOT_CONFIGURED",
                    "Máy chủ chưa có khóa mã hóa (AI_CREDENTIALS_ENCRYPTION_KEY) nên chưa lưu được khóa API.");
        }
        try {
            return AesGcmText.encrypt(key, apiKey);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to encrypt an AI provider key", ex);
        }
    }

    public String decrypt(String encrypted) {
        try {
            if (key != null && AesGcmText.isEncrypted(encrypted)) {
                return AesGcmText.decrypt(key, encrypted);
            }
        } catch (GeneralSecurityException ex) {
            // The server's encryption key changed since this key was saved; reported below.
        }
        throw new ApiException(
                HttpStatus.CONFLICT, "AI_API_KEY_UNREADABLE", "Không đọc được khóa API đã lưu. Hãy nhập lại khóa.");
    }
}
