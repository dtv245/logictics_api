package com.company.logicstic.tenancy;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class TenantMigrationLocationsTest {

    private final TenantMigrationBootstrapConfiguration configuration = new TenantMigrationBootstrapConfiguration();

    @Test
    void acceptsDeprecatedTenantOverrideWhenItMatchesSharedFlywayLocations() {
        var environment =
                new MockEnvironment().withProperty("TENANT_MIGRATION_LOCATIONS", "classpath:db/migration/tenant");
        var properties = new TenancyProperties();

        assertDoesNotThrow(() -> configuration
                .validateTenantMigrationLocations(environment, properties)
                .afterPropertiesSet());
    }

    @Test
    void failsFastWhenDeprecatedTenantOverrideWouldRunADifferentMigrationSet() {
        var environment = new MockEnvironment()
                .withProperty(
                        "TENANT_MIGRATION_LOCATIONS", "classpath:db/migration/tenant,classpath:db/migration/obsolete");
        var properties = new TenancyProperties();

        assertThrows(
                IllegalStateException.class,
                () -> configuration
                        .validateTenantMigrationLocations(environment, properties)
                        .afterPropertiesSet());
    }
}
