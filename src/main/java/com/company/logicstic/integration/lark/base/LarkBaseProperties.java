package com.company.logicstic.integration.lark.base;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.lark.base")
@Validated
public record LarkBaseProperties(
    boolean enabled,
    @NotNull String appToken,
    @NotNull String loadsTableId,
    @NotNull String driversTableId) {

  public LarkBaseProperties {
    if (appToken == null) {
      appToken = "";
    }
    if (loadsTableId == null) {
      loadsTableId = "";
    }
    if (driversTableId == null) {
      driversTableId = "";
    }
  }
}
