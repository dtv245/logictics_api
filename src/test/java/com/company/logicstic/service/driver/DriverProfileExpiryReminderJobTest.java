package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.repository.DriverExpiringItemRepository;
import com.company.logicstic.repository.DriverExpiringItemRepository.DriverExpiringItemRow;
import com.company.logicstic.service.system.NotificationWriter;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class DriverProfileExpiryReminderJobTest {
    @SuppressWarnings("unchecked")
    private ObjectProvider<com.company.logicstic.tenancy.TenantRegistryService> registry() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<com.company.logicstic.tenancy.TenantDataSourceService> tenants() {
        return mock(ObjectProvider.class);
    }

    @Test
    void scansOnlyThresholdDatesForSingleDatabaseMode() {
        var repository = mock(DriverExpiringItemRepository.class);
        when(repository.findPage(any(), any(), isNull(), isNull(), anyString(), any(Pageable.class)))
                .thenReturn(List.of());
        var calculator = new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh") {
            @Override
            public LocalDate currentDate() {
                return LocalDate.of(2026, 10, 30);
            }
        };
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var registry = registry();
        var tenants = tenants();
        var job = new DriverProfileExpiryReminderJob(
                repository, calculator, false, true, "30,7", registry, tenants, jdbc, mock(NotificationWriter.class));

        job.scanDaily();

        verify(repository)
                .findPage(
                        eq(LocalDate.of(2026, 11, 29)),
                        eq(LocalDate.of(2026, 11, 29)),
                        isNull(),
                        isNull(),
                        eq("Asia/Ho_Chi_Minh"),
                        any(Pageable.class));
        verify(repository)
                .findPage(
                        eq(LocalDate.of(2026, 11, 6)),
                        eq(LocalDate.of(2026, 11, 6)),
                        isNull(),
                        isNull(),
                        eq("Asia/Ho_Chi_Minh"),
                        any(Pageable.class));
        verifyNoInteractions(registry, tenants);
    }

    @Test
    void createsOneIdempotentReminderPerDriverAndDocument() {
        var repository = mock(DriverExpiringItemRepository.class);
        var item = new DriverExpiringItemRow(
                UUID.randomUUID(), UUID.randomUUID(), "Driver", "LICENSE", "GPLX", LocalDate.of(2026, 11, 29));
        when(repository.findPage(any(), any(), isNull(), isNull(), anyString(), any(Pageable.class)))
                .thenReturn(List.of(item), List.of());
        var calculator = new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh") {
            @Override
            public LocalDate currentDate() {
                return LocalDate.of(2026, 10, 30);
            }
        };
        var writer = mock(NotificationWriter.class);
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var job = new DriverProfileExpiryReminderJob(
                repository, calculator, false, true, "30", registry(), tenants(), jdbc, writer);

        job.scanDaily();

        verify(writer)
                .create(
                        eq(jdbc),
                        eq(item.driverId()),
                        eq("Driver document expiry reminder"),
                        contains("GPLX"),
                        eq("driver-expiry:LICENSE:" + item.itemId() + ":2026-11-29:30"),
                        eq(com.company.logicstic.common.enums.NotificationSeverity.MEDIUM),
                        eq(com.company.logicstic.common.enums.NotificationEventType.DRIVER_DOCUMENT_EXPIRY));
    }

    @Test
    void expiryReminderSeverityRisesInTheLastWeek() {
        assertEquals(
                com.company.logicstic.common.enums.NotificationSeverity.MEDIUM,
                DriverProfileExpiryReminderJob.expirySeverity(30));
        assertEquals(
                com.company.logicstic.common.enums.NotificationSeverity.HIGH,
                DriverProfileExpiryReminderJob.expirySeverity(7));
        assertEquals(
                com.company.logicstic.common.enums.NotificationSeverity.HIGH,
                DriverProfileExpiryReminderJob.expirySeverity(0));
    }

    @Test
    void skipsScanWhenDisabledByConfiguration() {
        var repository = mock(DriverExpiringItemRepository.class);
        var job = new DriverProfileExpiryReminderJob(
                repository,
                new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh"),
                false,
                false,
                "30,7",
                registry(),
                tenants(),
                mock(NamedParameterJdbcTemplate.class),
                mock(NotificationWriter.class));

        job.scanDaily();

        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidThresholdConfiguration() {
        assertEquals(List.of(7, 30), DriverProfileExpiryReminderJob.parseThresholds(" 30, 7 "));
        assertThrows(IllegalArgumentException.class, () -> DriverProfileExpiryReminderJob.parseThresholds(""));
        assertThrows(IllegalArgumentException.class, () -> DriverProfileExpiryReminderJob.parseThresholds("0,7"));
        assertThrows(IllegalArgumentException.class, () -> DriverProfileExpiryReminderJob.parseThresholds("--1"));
        assertThrows(IllegalArgumentException.class, () -> DriverProfileExpiryReminderJob.parseThresholds("366"));
    }
}
