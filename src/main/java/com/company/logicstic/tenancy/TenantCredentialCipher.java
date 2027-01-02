package com.company.logicstic.tenancy;

import com.company.logicstic.common.AesGcmText;
import java.security.GeneralSecurityException;
import javax.crypto.SecretKey;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.tenancy", name = "enabled", havingValue = "true")
public class TenantCredentialCipher {

    private final TenancyProperties properties;

    public String encrypt(String plaintext) {
        if (!StringUtils.hasText(plaintext)) {
            throw new IllegalArgumentException("Tenant database password must not be blank");
        }
        try {
            return AesGcmText.encrypt(secretKey(), plaintext);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to encrypt tenant database password", ex);
        }
    }

    public String decrypt(String encryptedValue) {
        if (!AesGcmText.isEncrypted(encryptedValue)) {
            throw new IllegalArgumentException("Tenant database password is not encrypted with the expected format");
        }
        try {
            return AesGcmText.decrypt(secretKey(), encryptedValue);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to decrypt tenant database password", ex);
        }
    }

    private SecretKey secretKey() {
        String configuredKey = properties.getRegistry().getEncryptionKey();
        if (!StringUtils.hasText(configuredKey)) {
            throw new IllegalStateException(
                    "Missing required configuration: 'app.tenancy.registry.encryption-key' "
                            + "(environment variable: TENANT_REGISTRY_ENCRYPTION_KEY). "
                            + "A Base64-encoded 16, 24, or 32-byte AES key is required for tenant database credential encryption.");
        }
        return AesGcmText.key(configuredKey, "Tenant registry encryption key");
    }
}
