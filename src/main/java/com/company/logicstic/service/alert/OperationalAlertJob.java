package com.company.logicstic.service.alert;

import com.company.logicstic.tenancy.TenantDataSourceService;
import com.company.logicstic.tenancy.TenantRegistryRecord;
import com.company.logicstic.tenancy.TenantRegistryService;
import java.time.Instant;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the alert scan for every tenant. An interval instead of a fixed time of day lets an
 * instance that was asleep catch up shortly after it starts.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.alerts", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OperationalAlertJob {

    private final OperationalAlertScanner scanner;
    private final boolean tenancyEnabled;
    private final ObjectProvider<TenantRegistryService> tenantRegistry;
    private final ObjectProvider<TenantDataSourceService> tenantDataSources;
    private final NamedParameterJdbcTemplate jdbc;

    public OperationalAlertJob(
            OperationalAlertScanner scanner,
            @Value("${app.tenancy.enabled:false}") boolean tenancyEnabled,
            ObjectProvider<TenantRegistryService> tenantRegistry,
            ObjectProvider<TenantDataSourceService> tenantDataSources,
            NamedParameterJdbcTemplate jdbc) {
        this.scanner = scanner;
        this.tenancyEnabled = tenancyEnabled;
        this.tenantRegistry = tenantRegistry;
        this.tenantDataSources = tenantDataSources;
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "${app.alerts.scan-interval:PT5M}", initialDelayString = "PT1M")
    public void run() {
        if (!tenancyEnabled) {
            scan(null, jdbc);
            return;
        }
        TenantRegistryService registry = tenantRegistry.getIfAvailable();
        TenantDataSourceService dataSources = tenantDataSources.getIfAvailable();
        if (registry == null || dataSources == null) {
            log.error("Operational alert scan is unavailable because tenant services are not configured");
            return;
        }
        for (TenantRegistryRecord tenant : registry.findAllActiveTenants()) {
            scanTenant(tenant, dataSources);
        }
    }

    private void scanTenant(TenantRegistryRecord tenant, TenantDataSourceService dataSources) {
        DataSource dataSource = null;
        try {
            dataSource = dataSources.buildTemporaryDataSource(tenant);
            scan(tenant.tenantId(), new NamedParameterJdbcTemplate(dataSource));
        } catch (RuntimeException ex) {
            log.error(
                    "Operational alert scan could not open tenantId={}, errorType={}",
                    tenant.tenantId(),
                    ex.getClass().getSimpleName());
        } finally {
            if (dataSource instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception ignored) {
                    log.warn("Operational alert datasource close failed for tenantId={}", tenant.tenantId());
                }
            }
        }
    }

    private void scan(String tenantId, NamedParameterJdbcTemplate target) {
        try {
            int created = scanner.scan(target, Instant.now());
            if (created > 0) {
                log.info("Operational alerts created: tenantId={}, count={}", tenantId, created);
            }
        } catch (RuntimeException ex) {
            // Database messages may contain row values; log the type only.
            log.error(
                    "Operational alert scan failed: tenantId={}, errorType={}",
                    tenantId,
                    ex.getClass().getSimpleName());
        }
    }
}
