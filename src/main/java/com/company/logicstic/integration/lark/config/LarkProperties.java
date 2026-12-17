package com.company.logicstic.integration.lark.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.lark")
@Validated
public record LarkProperties(
    boolean enabled,
    String appId,
    String appSecret,
    String redirectUri,
    @NotBlank String baseUrl,
    String jwtSecret,
    @NotBlank String jwtIssuer,
    @NotNull Duration jwtTtl,
    @NotNull Duration stateTtl,
    @NotBlank String defaultTenantId,
    @NotNull String verificationToken,
    @NotNull String encryptKey) {

  /** Preserve existing authentication and Base client construction. */
  public LarkProperties(boolean enabled, String appId, String appSecret, String redirectUri,
      String baseUrl, String jwtSecret, String jwtIssuer, Duration jwtTtl, Duration stateTtl,
      String defaultTenantId) {
    this(enabled, appId, appSecret, redirectUri, baseUrl, jwtSecret, jwtIssuer, jwtTtl,
        stateTtl, defaultTenantId, "", "");
  }

  @org.springframework.boot.context.properties.bind.ConstructorBinding
  public LarkProperties {
    verificationToken = verificationToken == null ? "" : verificationToken;
    encryptKey = encryptKey == null ? "" : encryptKey;
    if (baseUrl == null || baseUrl.isBlank()) {
      baseUrl = "https://open.larksuite.com";
    }
    if (jwtIssuer == null || jwtIssuer.isBlank()) {
      jwtIssuer = "https://open.larksuite.com";
    }
    if (enabled && (jwtSecret == null || jwtSecret.isBlank()
        || jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32
        || jwtSecret.startsWith("logistics-lark-default-secret-key-")
        || jwtSecret.startsWith("your-secure-jwt-secret-")))
      throw new IllegalArgumentException("LARK_JWT_SECRET must be explicitly configured with at least 32 UTF-8 bytes; shared defaults are forbidden");
    if (jwtTtl == null) {
      jwtTtl = Duration.ofHours(8);
    }
    if (stateTtl == null) {
      stateTtl = Duration.ofMinutes(15);
    }
    if (defaultTenantId == null || defaultTenantId.isBlank()) {
      defaultTenantId = "local-development";
    }
  }

  @Override
  public String toString() {
    return "LarkProperties[enabled=" + enabled + ", credentials=<redacted>]";
  }
}
