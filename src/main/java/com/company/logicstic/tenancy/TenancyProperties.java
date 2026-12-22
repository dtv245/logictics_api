package com.company.logicstic.tenancy;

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
}
