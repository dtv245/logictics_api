package com.company.logicstic.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TenancyPropertiesTest {

    @Test
    void tenantMigrationLocationRemainsTenantOnly() {
        assertThat(new TenancyProperties().getMigration().getLocations())
                .containsExactly("classpath:db/migration/tenant");
    }
}
