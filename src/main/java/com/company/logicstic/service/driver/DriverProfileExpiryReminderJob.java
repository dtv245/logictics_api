package com.company.logicstic.service.driver;

import com.company.logicstic.common.enums.NotificationEventType;
import com.company.logicstic.common.enums.NotificationSeverity;
import com.company.logicstic.repository.DriverExpiringItemRepository;
import com.company.logicstic.repository.DriverExpiringItemRepository.DriverExpiringItemRow;
import com.company.logicstic.service.system.NotificationWriter;
import com.company.logicstic.tenancy.TenantDataSourceService;
import com.company.logicstic.tenancy.TenantRegistryRecord;
import com.company.logicstic.tenancy.TenantRegistryService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Creates one idempotent reminder notification per driver and expiring document
 * when the document reaches a configured threshold.
 */
@Slf4j
@Component
public class DriverProfileExpiryReminderJob {
    private static final int PAGE_SIZE = 100;
    private static final DateTimeFormatter EXPIRY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_THRESHOLD_DAYS = 365;

    private final DriverExpiringItemRepository repository;
    private final DriverExpiryStatusCalculator statusCalculator;
    private final boolean tenancyEnabled;
    private final boolean scanEnabled;
    private final List<Integer> thresholds;
    private final ObjectProvider<TenantRegistryService> tenantRegistry;
    private final ObjectProvider<TenantDataSourceService> tenantDataSources;
    private final NamedParameterJdbcTemplate jdbc;
    private final NotificationWriter notificationWriter;

    public DriverProfileExpiryReminderJob(
            DriverExpiringItemRepository repository,
            DriverExpiryStatusCalculator statusCalculator,
            @Value("${app.tenancy.enabled:false}") boolean tenancyEnabled,
            @Value("${app.driver-profile.expiry-scan.enabled:true}") boolean scanEnabled,
            @Value("${app.driver-profile.expiry-thresholds:30,7}") String configuredThresholds,
            ObjectProvider<TenantRegistryService> tenantRegistry,
            ObjectProvider<TenantDataSourceService> tenantDataSources,
            NamedParameterJdbcTemplate jdbc,
            NotificationWriter notificationWriter) {
        this.repository = repository;
        this.statusCalculator = statusCalculator;
        this.tenancyEnabled = tenancyEnabled;
        this.scanEnabled = scanEnabled;
        this.thresholds = parseThresholds(configuredThresholds);
        this.tenantRegistry = tenantRegistry;
        this.tenantDataSources = tenantDataSources;
        this.jdbc = jdbc;
        this.notificationWriter = notificationWriter;
    }

    @Scheduled(
            cron = "${app.driver-profile.expiry-scan-cron:0 0 8 * * *}",
            zone = "${app.driver-profile.time-zone:Asia/Ho_Chi_Minh}")
    public void scanDaily() {
        if (!scanEnabled) {
            return;
        }
        if (!tenancyEnabled) {
            scan(repository, null, jdbc);
            return;
        }
        TenantRegistryService registry = tenantRegistry.getIfAvailable();
        TenantDataSourceService dataSources = tenantDataSources.getIfAvailable();
        if (registry == null || dataSources == null) {
            log.error("Driver profile expiry scan is unavailable because tenant services are not configured");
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
            var tenantJdbc = new NamedParameterJdbcTemplate(dataSource);
            scan(new DriverExpiringItemRepository(tenantJdbc), tenant.tenantId(), tenantJdbc);
        } catch (RuntimeException ex) {
            // Database URLs, registry credentials, and exception messages are deliberately omitted.
            log.error(
                    "Driver profile expiry scan failed for tenantId={}, errorType={}",
                    tenant.tenantId(),
                    ex.getClass().getSimpleName());
        } finally {
            if (dataSource instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception ignored) {
                    log.warn("Driver profile expiry scan datasource close failed for tenantId={}", tenant.tenantId());
                }
            }
        }
    }

    private void scan(DriverExpiringItemRepository target, String tenantId, NamedParameterJdbcTemplate targetJdbc) {
        LocalDate today = statusCalculator.currentDate();
        for (int threshold : thresholds) {
            LocalDate expiryDate = today.plusDays(threshold);
            int page = 0;
            List<DriverExpiringItemRow> items;
            do {
                items = target.findPage(
                        expiryDate,
                        expiryDate,
                        null,
                        null,
                        statusCalculator.timeZoneId(),
                        PageRequest.of(page++, PAGE_SIZE));
                for (DriverExpiringItemRow item : items) {
                    createReminder(targetJdbc, item, threshold, tenantId);
                }
            } while (items.size() == PAGE_SIZE);
        }
    }

    /** One week or less before expiry needs action now; earlier reminders are for planning. */
    static NotificationSeverity expirySeverity(int daysRemaining) {
        return daysRemaining <= 7 ? NotificationSeverity.HIGH : NotificationSeverity.MEDIUM;
    }

    private void createReminder(
            NamedParameterJdbcTemplate targetJdbc, DriverExpiringItemRow item, int threshold, String tenantId) {
        String dedupeKey =
                "driver-expiry:" + item.type() + ":" + item.itemId() + ":" + item.expiryDate() + ":" + threshold;
        String title = "Giấy tờ tài xế sắp hết hạn";
        String message = String.format(
                "%s hết hạn ngày %s (còn %d ngày).", item.itemName(), EXPIRY_DATE.format(item.expiryDate()), threshold);
        try {
            boolean created = notificationWriter.create(
                    targetJdbc,
                    item.driverId(),
                    title,
                    message,
                    dedupeKey,
                    expirySeverity(threshold),
                    NotificationEventType.DRIVER_DOCUMENT_EXPIRY);
            if (created) {
                log.info(
                        "Driver compliance expiry notification created: tenantId={}, type={}, daysUntilExpiry={}",
                        tenantId,
                        item.type(),
                        threshold);
            }
        } catch (RuntimeException ex) {
            // One failed recipient must not abort the remaining reminders.
            log.error(
                    "Driver compliance expiry notification failed: tenantId={}, type={}, errorType={}",
                    tenantId,
                    item.type(),
                    ex.getClass().getSimpleName());
        }
    }

    static List<Integer> parseThresholds(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new IllegalArgumentException("app.driver-profile.expiry-thresholds must not be empty");
        }
        Set<Integer> values = new LinkedHashSet<>();
        for (String token : raw.split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            final int value;
            try {
                value = Integer.parseInt(trimmed);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(
                        "app.driver-profile.expiry-thresholds must be a comma-separated list of integers", ex);
            }
            if (value <= 0 || value > MAX_THRESHOLD_DAYS) {
                throw new IllegalArgumentException(
                        "app.driver-profile.expiry-thresholds values must be between 1 and " + MAX_THRESHOLD_DAYS);
            }
            values.add(value);
        }
        if (values.isEmpty()) {
            throw new IllegalArgumentException("app.driver-profile.expiry-thresholds must contain at least one value");
        }
        return List.copyOf(new TreeSet<>(values));
    }
}
