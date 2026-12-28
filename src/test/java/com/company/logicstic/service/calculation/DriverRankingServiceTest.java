package com.company.logicstic.service.calculation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.dto.report.DriverRankingItem;
import com.company.logicstic.dto.report.DriverRankingReport;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.repository.DriverRankingReadRepository;
import com.company.logicstic.repository.DriverRankingReadRepository.DriverMiles;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckDeliveries;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckDrivers;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckExceptions;
import com.company.logicstic.repository.DriverRankingReadRepository.TruckInvoices;
import com.company.logicstic.repository.EmployeeRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DriverRankingServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private DriverRankingReadRepository rankingRepository;

    private DriverRankingService rankingService;

    @BeforeEach
    void setUp() {
        rankingService = new DriverRankingService(employeeRepository, rankingRepository, ZoneOffset.UTC);
    }

    @Test
    @DisplayName("Returns empty drivers list when no drivers exist")
    void testGetRankingNoDrivers() {
        when(employeeRepository.findAllByEmployeeType(EmployeeType.DRIVER)).thenReturn(List.of());

        DriverRankingReport report =
                rankingService.getRanking(LocalDate.of(2026, 9, 16), LocalDate.of(2026, 10, 16), "USD", "score", 10);

        assertNotNull(report);
        assertTrue(report.drivers().isEmpty());
        assertEquals("USD", report.currency());
        assertEquals("score", report.sortBy());
        assertFalse(report.isMock());
    }

    @Test
    @DisplayName("Calculates score, ranks and limits correctly for multiple drivers")
    void testGetRankingCalculationAndSorting() {
        Employee driver1 = new Employee();
        driver1.setId(UUID.randomUUID());
        driver1.setEmployeeType(EmployeeType.DRIVER);
        driver1.setFirstName("Alice");
        driver1.setLastName("Smith");

        Employee driver2 = new Employee();
        driver2.setId(UUID.randomUUID());
        driver2.setEmployeeType(EmployeeType.DRIVER);
        driver2.setFirstName("Bob");
        driver2.setLastName("Jones");

        when(employeeRepository.findAllByEmployeeType(EmployeeType.DRIVER)).thenReturn(List.of(driver1, driver2));

        OffsetDateTime from = OffsetDateTime.of(2026, 9, 16, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime to = OffsetDateTime.of(2026, 10, 17, 0, 0, 0, 0, ZoneOffset.UTC);
        when(rankingRepository.sumMilesByDriver(from, to))
                .thenReturn(List.of(
                        new DriverMiles(driver1.getId(), new BigDecimal("1000.0")),
                        new DriverMiles(driver2.getId(), new BigDecimal("500.0"))));

        // One load each: on time for driver 1; late and with an exception for driver 2.
        UUID truck1 = UUID.randomUUID();
        UUID truck2 = UUID.randomUUID();
        when(rankingRepository.findTruckDrivers())
                .thenReturn(List.of(
                        new TruckDrivers(truck1, driver1.getId(), null),
                        new TruckDrivers(truck2, driver2.getId(), null)));
        when(rankingRepository.countDeliveriesByTruck(from, to))
                .thenReturn(List.of(new TruckDeliveries(truck1, 1, 1), new TruckDeliveries(truck2, 1, 0)));
        when(rankingRepository.countExceptionsByTruck(from, to)).thenReturn(List.of(new TruckExceptions(truck2, 1)));
        when(rankingRepository.sumInvoicesByTruck(from, to))
                .thenReturn(List.of(
                        new TruckInvoices(truck1, "PAID", "USD", new BigDecimal("2000.00")),
                        new TruckInvoices(truck2, "SENT", "USD", new BigDecimal("800.00"))));

        // Execute ranking
        DriverRankingReport report =
                rankingService.getRanking(LocalDate.of(2026, 9, 16), LocalDate.of(2026, 10, 16), "USD", "score", 10);

        assertNotNull(report);
        assertEquals(2, report.drivers().size());

        DriverRankingItem topDriver = report.drivers().get(0);
        assertEquals(driver1.getId().toString(), topDriver.driverId());
        assertEquals("Alice Smith", topDriver.driverName());
        assertEquals(1, topDriver.rank());
        assertEquals(1, topDriver.completedLoads());
        assertEquals(new BigDecimal("100.0"), topDriver.onTimePercent());
        assertEquals(new BigDecimal("1000.0"), topDriver.totalMiles());
        assertEquals(new BigDecimal("2000.00"), topDriver.revenue());
        assertEquals(0, topDriver.exceptionsCount());
        assertFalse(topDriver.isMock());

        DriverRankingItem secondDriver = report.drivers().get(1);
        assertEquals(driver2.getId().toString(), secondDriver.driverId());
        assertEquals("Bob Jones", secondDriver.driverName());
        assertEquals(2, secondDriver.rank());
        assertEquals(1, secondDriver.completedLoads());
        assertEquals(new BigDecimal("0.0"), secondDriver.onTimePercent());
        assertEquals(1, secondDriver.exceptionsCount());

        assertTrue(topDriver.score().compareTo(secondDriver.score()) > 0);

        // Test limit=1
        DriverRankingReport limited =
                rankingService.getRanking(LocalDate.of(2026, 9, 16), LocalDate.of(2026, 10, 16), "USD", "score", 1);
        assertEquals(1, limited.drivers().size());
        assertEquals(driver1.getId().toString(), limited.drivers().get(0).driverId());
    }

    @Test
    @DisplayName("Only issued invoices in the report currency count, and a driver without loads has no score")
    void revenueAndMissingDataFollowTheRules() {
        Employee busy = driver("Alice");
        Employee idle = driver("Bob");
        when(employeeRepository.findAllByEmployeeType(EmployeeType.DRIVER)).thenReturn(List.of(idle, busy));
        UUID truck = UUID.randomUUID();
        when(rankingRepository.findTruckDrivers()).thenReturn(List.of(new TruckDrivers(truck, busy.getId(), null)));
        when(rankingRepository.sumMilesByDriver(any(), any()))
                .thenReturn(List.of(
                        new DriverMiles(busy.getId(), new BigDecimal("500")),
                        new DriverMiles(idle.getId(), new BigDecimal("1000"))));
        when(rankingRepository.countDeliveriesByTruck(any(), any()))
                .thenReturn(List.of(new TruckDeliveries(truck, 4, 3)));
        when(rankingRepository.countExceptionsByTruck(any(), any())).thenReturn(List.of(new TruckExceptions(truck, 1)));
        when(rankingRepository.sumInvoicesByTruck(any(), any()))
                .thenReturn(List.of(
                        new TruckInvoices(truck, "PAID", "USD", new BigDecimal("900")),
                        new TruckInvoices(truck, "ISSUED", "USD", new BigDecimal("-100")),
                        new TruckInvoices(truck, "DRAFT", "USD", new BigDecimal("5000")),
                        new TruckInvoices(truck, "CANCELLED", "USD", new BigDecimal("7000")),
                        new TruckInvoices(truck, "PAID", "VND", new BigDecimal("9000000"))));

        List<DriverRankingItem> drivers =
                rankingService.getRanking(null, null, "USD", "score", 10).drivers();

        DriverRankingItem first = drivers.getFirst();
        assertEquals("Alice", first.driverName());
        assertEquals(new BigDecimal("800.00"), first.revenue());
        assertEquals(new BigDecimal("75.0"), first.onTimePercent());
        // 0.4 x 75 on time + 0.3 x 50 miles + 0.3 x 100 revenue - 2 for one exception
        assertEquals(new BigDecimal("73.0"), first.score());
        assertEquals(MetricAvailability.AVAILABLE, first.scoreMetric().availability());

        DriverRankingItem last = drivers.getLast();
        assertEquals("Bob", last.driverName());
        assertNull(last.onTimePercent());
        assertNull(last.score());
        assertEquals("INSUFFICIENT_DATA", last.scoreMetric().reason());
        assertEquals(
                "Bob",
                rankingService
                        .getRanking(null, null, "USD", "onTimePercent", 10)
                        .drivers()
                        .getLast()
                        .driverName());
    }

    private static Employee driver(String firstName) {
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setEmployeeType(EmployeeType.DRIVER);
        driver.setFirstName(firstName);
        return driver;
    }
}
