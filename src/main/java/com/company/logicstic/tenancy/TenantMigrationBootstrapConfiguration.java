package com.company.logicstic.tenancy;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Boot never migrates the unbound router; readiness waits for the explicit tenant batch. */
@Configuration
@ConditionalOnProperty(prefix = "app.tenancy", name = "enabled", havingValue = "true")
public class TenantMigrationBootstrapConfiguration {
    @Bean
    public FilterRegistrationBean<TenantJwtClaimFilter> tenantFilterRegistration(TenantJwtClaimFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false); // Ordered inside the security chain after validated JWT authentication.
        return registration;
    }

    @Bean
    public FlywayMigrationStrategy routedFlywayMigrationStrategy() {
        return routingFlyway -> {
            /* TenantMigrationService owns each physical tenant schema. */
        };
    }

    @Bean
    public InitializingBean validateTenantMigrationLocations(Environment environment, TenancyProperties properties) {
        return () -> {
            String legacyOverride = environment.getProperty("TENANT_MIGRATION_LOCATIONS");
            if (legacyOverride == null || legacyOverride.isBlank()) {
                return;
            }

            List<String> legacyLocations = Arrays.stream(legacyOverride.split(","))
                    .map(String::trim)
                    .filter(location -> !location.isEmpty())
                    .toList();
            List<String> configuredLocations = properties.getMigration().getLocations();
            if (!Objects.equals(legacyLocations, configuredLocations)) {
                throw new IllegalStateException("TENANT_MIGRATION_LOCATIONS differs from spring.flyway.locations; "
                        + "use SPRING_FLYWAY_LOCATIONS as the single tenant and single-database migration source");
            }
            LoggerFactory.getLogger(TenantMigrationBootstrapConfiguration.class)
                    .warn("TENANT_MIGRATION_LOCATIONS is deprecated; use SPRING_FLYWAY_LOCATIONS");
        };
    }

    @ConditionalOnProperty(prefix = "spring.flyway", name = "enabled", havingValue = "true", matchIfMissing = true)
    @Bean
    public ApplicationRunner migrateActiveTenants(TenantMigrationService migrations) {
        return args -> {
            var report = migrations.migrateAllActiveTenants();
            if (!report.success()) {
                throw new IllegalStateException("Tenant migration batch stopped; migrated=" + report.migratedTenants()
                        + ", pending=" + report.pendingTenants() + ", failed=" + report.failedTenant());
            }
        };
    }
}
