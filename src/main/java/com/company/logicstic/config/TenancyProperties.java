package com.company.logicstic.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.tenancy")
public class TenancyProperties {

    private boolean enabled;

    @Valid
    @NotNull
    private Registry registry = new Registry();

    @Valid
    @NotNull
    private Pool pool = new Pool();

    @Valid
    @NotNull
    private Migration migration = new Migration();

    @Valid
    @NotNull
    private ControlMigration controlMigration = new ControlMigration();

    @Valid
    @NotNull
    private Provisioning provisioning = new Provisioning();

    @Getter
    @Setter
    public static class Registry {
        private String url;
        private String username;
        private String password;
        @NotBlank
        private String driverClassName = "org.postgresql.Driver";
        private String encryptionKey;
        private boolean autoInitialize = true;
    }

    @Getter
    @Setter
    public static class Pool {
        @Positive
        private int maxTenantPools = 100;
        @Positive
        private int maximumPoolSize = 10;
        @PositiveOrZero
        private int minimumIdle = 1;
        @Positive
        private long connectionTimeoutMs = 30_000L;
        @Positive
        private long idleTimeoutMs = 600_000L;
    }

    @Getter
    @Setter
    public static class Migration {
        private List<String> locations = new ArrayList<>(List.of("classpath:db/migration/tenant"));
    }

    @Getter
    @Setter
    public static class ControlMigration {
        /** Control migrations require an explicit operator opt-in. */
        private boolean executionEnabled;
    }

    @Getter
    @Setter
    public static class Provisioning {
        private String adminUrl;
        private String adminUsername;
        private String adminPassword;
        private String templateDatabase;
    }
}
