package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Verifies the new executive endpoints against real PostgreSQL rows: invoice
 * revenue, settled-payment aging, approved-expense categories, trip mileage and
 * the current-terminal container FK.
 */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false"
        })
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ExecutiveReportingPostgresTest {

    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("executive_reporting_test");

    static {
        DATABASE.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private WebApplicationContext web;

    private final JsonMapper json = JsonMapper.builder().build();
    private UUID terminalA;
    private UUID terminalB;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
    }

    @BeforeAll
    void seed() {
        UUID customerA = UUID.randomUUID();
        UUID customerB = UUID.randomUUID();
        UUID customerC = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO customers(id,name,status,is_vat_exempt) VALUES (?,?,'ACTIVE',false)", customerA, "Acme");
        jdbc.update(
                "INSERT INTO customers(id,name,status,is_vat_exempt) VALUES (?,?,'ACTIVE',false)", customerB, "Beta");
        jdbc.update(
                "INSERT INTO customers(id,name,status,is_vat_exempt) VALUES (?,?,'INACTIVE',false)",
                customerC,
                "Gamma");

        UUID truck1 = UUID.randomUUID();
        UUID truck2 = UUID.randomUUID();
        insertTruck(truck1, "exec-truck-1");
        insertTruck(truck2, "exec-truck-2");

        // Revenue window: all five invoices were created in October 2026.
        UUID invoiceA = invoice(customerA, "ISSUED", "1000.00", "2026-10-02T10:00:00Z", "2026-10-01T00:00:00Z");
        UUID invoiceB = invoice(customerB, "PARTIALLY_PAID", "500.00", "2026-10-03T10:00:00Z", "2026-11-20T00:00:00Z");
        invoice(null, "ISSUED", "200.00", "2026-10-04T10:00:00Z", null);
        UUID invoicePaid = invoice(customerA, "PAID", "300.00", "2026-10-05T10:00:00Z", "2026-10-10T00:00:00Z");
        invoice(customerB, "PAID", "300.00", "2026-10-06T10:00:00Z", "2026-11-01T00:00:00Z");

        // Legacy row with a negative economic sign but no purpose label: it is
        // not a collectible debit and must not inflate receivables.
        jdbc.update("""
                INSERT INTO invoices(id,type,status,due_date,customer_id,created_at,
                                     subtotal_amount,subtotal_currency,tax_total_amount,tax_total_currency,
                                     total_amount,total_currency,economic_sign)
                VALUES (?,'FREIGHT','ISSUED','2026-11-10T00:00:00Z',?, '2026-11-01T10:00:00Z',
                        900.00,'USD',0,'USD',900.00,'USD',-1)
                """, UUID.randomUUID(), customerA);

        payment(invoiceB, "200.00", "COMPLETED");
        payment(invoicePaid, "300.00", "SETTLED");
        payment(invoiceA, "50.00", "PENDING");

        expense("FUEL", "100.00", "2026-10-10T10:00:00Z", truck1, null);
        expense("MAINTENANCE", "50.00", "2026-10-12T10:00:00Z", truck1, null);
        expense("OTHER", "10.00", "2026-10-13T10:00:00Z", truck1, truck2);
        jdbc.update("""
                INSERT INTO expenses(id,type,status,expense_date,amount_amount,amount_currency,category,truck_id)
                VALUES (?, 'FUEL', 'DRAFT', '2026-10-14T10:00:00Z', 999.00, 'USD', 'FUEL', ?)
                """, UUID.randomUUID(), truck1);
        jdbc.update("""
                INSERT INTO expenses(id,type,status,expense_date,amount_amount,amount_currency,category,truck_id)
                VALUES (?, 'FUEL', 'APPROVED', '2026-09-15T10:00:00Z', 80.00, 'USD', 'FUEL', ?)
                """, UUID.randomUUID(), truck1);

        jdbc.update("""
                INSERT INTO maintenance_records(id,truck_id,maintenance_type,service_date,odometer_reading,
                                               labor_cost,parts_cost,total_cost)
                VALUES (?,?,'PREVENTIVE','2026-10-20T10:00:00Z',100000,40.00,30.00,70.00)
                """, UUID.randomUUID(), truck1);

        trip(truck1, "2026-10-05T08:00:00Z", "2026-10-06T08:00:00Z", "80.000", "20.000", "120.000");
        trip(truck2, "2026-10-07T08:00:00Z", "2026-10-08T08:00:00Z", "70.000", "30.000", "100.000");
        // One complete and one mileage-incomplete November trip drive the PARTIAL path.
        trip(truck1, "2026-11-02T08:00:00Z", "2026-11-03T08:00:00Z", "40.000", "5.000", "50.000");
        trip(truck2, "2026-11-05T08:00:00Z", "2026-11-06T08:00:00Z", null, "10.000", "100.000");

        // January 2027 deliveries: exactly at the start, at the last instant, and just outside on either side.
        load(customerA, "2026-12-31T22:00:00Z", "2027-01-01T00:00:00Z", "2027-01-01T00:00:00Z");
        load(customerA, null, "2027-01-31T22:59:59.999999Z", "2027-01-31T23:59:59.999999Z");
        load(customerA, "2027-01-15T08:00:00Z", null, "2027-01-15T12:00:00Z");
        load(customerA, "2026-12-31T08:00:00Z", "2026-12-31T09:00:00Z", "2026-12-31T23:59:59.999999Z");
        load(customerA, "2027-01-31T08:00:00Z", "2027-01-31T09:00:00Z", "2027-02-01T00:00:00Z");
        load(customerA, "2027-01-20T08:00:00Z", "2027-01-21T08:00:00Z", null);
        // January 2027 trips have their actual miles; one of the two in February has not.
        trip(truck1, "2027-01-01T00:00:00Z", "2027-01-02T00:00:00Z", null, null, "10.500");
        trip(truck1, "2027-01-31T23:59:59.999999Z", "2027-02-02T00:00:00Z", null, null, "20.000");
        trip(truck1, "2027-02-01T00:00:00Z", "2027-02-03T00:00:00Z", null, null, "40.000");
        trip(truck2, "2027-02-10T00:00:00Z", "2027-02-11T00:00:00Z", null, null, null);

        terminalA = terminal("EXA", "Exec terminal A");
        terminalB = terminal("EXB", "Exec terminal B");
        container("CNT00000001", terminalA, "40GP", "available");
        container("CNT00000002", terminalA, "20GP", "booked");
        container("CNT00000003", terminalB, "40HC", "in_transit");
        container("CNT00000004", null, "20HC", "empty");
    }

    @Test
    void executiveSummaryUsesRealCountsAndExplicitUnavailableMetrics() throws Exception {
        var response = mvc().perform(get("/api/reports/executive-summary")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(response.getResponse().getContentAsString()).path("data");

        assertEquals(2, data.path("fleetSize").path("value").asInt());
        assertEquals("VEHICLES", data.path("fleetSize").path("unit").asString());
        assertEquals(2, data.path("activeCustomers").path("value").asInt());
        assertEquals(
                "UNAVAILABLE",
                data.path("onTimeDeliveryPct").path("availability").asString());
        assertEquals(
                "NO_DELIVERED_LOADS_IN_PERIOD",
                data.path("onTimeDeliveryPct").path("reason").asString());
        assertEquals(100.00, data.path("trucksWithLoadsPct").path("value").asDouble(), 0.001);
        assertEquals(75.00, data.path("loadedMilesPct").path("value").asDouble(), 0.001);
        assertEquals(
                "UNAVAILABLE",
                data.path("fleetUtilizationPct").path("availability").asString());
        assertEquals(
                "NO_VEHICLE_AVAILABILITY_HISTORY",
                data.path("fleetUtilizationPct").path("reason").asString());
        assertEquals("UNAVAILABLE", data.path("difotPct").path("availability").asString());
    }

    @Test
    void deliveryReportsCountOnlyLoadsDeliveredInsideThePeriod() throws Exception {
        var onTime = report("/api/reports/operations/on-time-delivery", "2027-01-01", "2027-01-31");
        assertEquals(2, onTime.path("totalEligibleLoads").asInt());
        assertEquals(1, onTime.path("onTimeLoads").asInt());
        assertEquals(50.00, onTime.path("otdPercentage").asDouble(), 0.001);
        assertEquals(30.00, onTime.path("averageDelayMinutes").asDouble(), 0.001);

        var delays = report("/api/reports/operations/delays", "2027-01-01", "2027-01-31");
        assertEquals(2, delays.path("eligibleLoads").asInt());
        assertEquals(1, delays.path("totalLateLoads").asInt());
        assertEquals(60.00, delays.path("averageDelayMinutes").asDouble(), 0.001);
        assertEquals(60.00, delays.path("maxDelayMinutes").asDouble(), 0.001);

        var transit = report("/api/reports/operations/transit-time", "2027-01-01", "2027-01-31");
        assertEquals(2, transit.path("eligibleLoadCount").asInt());
        assertEquals(180.00, transit.path("averageTransitMinutes").asDouble(), 0.001);
    }

    @Test
    void anOpenPeriodCountsEveryDeliveredLoad() throws Exception {
        assertEquals(
                4,
                report("/api/reports/operations/on-time-delivery", null, null)
                        .path("totalEligibleLoads")
                        .asInt());
        assertEquals(
                3,
                report("/api/reports/operations/on-time-delivery", "2027-01-01", null)
                        .path("totalEligibleLoads")
                        .asInt());
        assertEquals(
                3,
                report("/api/reports/operations/on-time-delivery", null, "2027-01-31")
                        .path("totalEligibleLoads")
                        .asInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/reports/profitability/by-lane", "/api/reports/profitability/by-truck"})
    void profitabilityCountsOnlyLoadsDeliveredInsideThePeriod(String path) throws Exception {
        assertEquals(3, loadCount(report(path, "2027-01-01", "2027-01-31")));
        assertEquals(4, loadCount(report(path, "2027-01-01", null)));
        assertEquals(4, loadCount(report(path, null, "2027-01-31")));
        assertEquals(0, loadCount(report(path, "2027-03-01", "2027-03-31")));

        long everyLoad = jdbc.queryForObject("SELECT count(*) FROM loads", Long.class);
        assertEquals(everyLoad, loadCount(report(path, null, null)));
    }

    private long loadCount(JsonNode rows) {
        long count = 0;
        for (JsonNode row : rows) {
            count += row.path("loadCount").asLong();
        }
        return count;
    }

    @Test
    void operatingCostPerMileUsesTripsDispatchedInThePeriodAndNeedsAllTheirMiles() throws Exception {
        var october = report("/api/reports/costs/known-operating-cpm", "2026-10-01", "2026-10-31");
        assertEquals(220.000, october.path("eligibleRecordedMiles").asDouble(), 0.0001);

        var january = report("/api/reports/costs/known-operating-cpm", "2027-01-01", "2027-01-31");
        assertEquals(30.500, january.path("eligibleRecordedMiles").asDouble(), 0.0001);

        var february = report("/api/reports/costs/known-operating-cpm", "2027-02-01", "2027-02-28");
        assertTrue(february.path("eligibleRecordedMiles").isNull());
    }

    private JsonNode report(String path, String from, String to) throws Exception {
        var request = get(path).with(user("admin").roles("ADMIN"));
        if (from != null) {
            request.param("from", from);
        }
        if (to != null) {
            request.param("to", to);
        }
        var response = mvc().perform(request).andExpect(status().isOk()).andReturn();
        return json.readTree(response.getResponse().getContentAsString()).path("data");
    }

    @Test
    void costBreakdownCountsApprovedExpensesOnceAndExcludesMaintenanceAndDerivedRows() throws Exception {
        var response = mvc().perform(get("/api/reports/costs/by-category")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .param("currency", "USD")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(response.getResponse().getContentAsString()).path("data");

        assertEquals(160.00, data.path("totalCost").path("value").asDouble(), 0.001);
        assertEquals("PARTIAL", data.path("totalCost").path("availability").asString());
        assertEquals("2026-08-31", data.path("previousPeriod").path("from").asString());
        assertEquals("2026-09-30", data.path("previousPeriod").path("to").asString());
        assertEquals(1, data.path("maintenanceRecordCount").asInt());
        assertEquals(
                "UNAVAILABLE", data.path("maintenanceCost").path("availability").asString());
        assertEquals(1, data.path("ambiguousTruckLinkCount").asInt());
        assertEquals(3, data.path("categories").size());
        assertEquals("FUEL", data.path("categories").get(0).path("category").asString());
        assertEquals(
                100.00,
                data.path("categories")
                        .get(0)
                        .path("currentTotal")
                        .path("value")
                        .asDouble(),
                0.001);
        assertEquals(
                80.00,
                data.path("categories")
                        .get(0)
                        .path("previousTotal")
                        .path("value")
                        .asDouble(),
                0.001);
        assertEquals(
                "MAINTENANCE", data.path("categories").get(1).path("category").asString());
        assertEquals(
                50.00,
                data.path("categories")
                        .get(1)
                        .path("currentTotal")
                        .path("value")
                        .asDouble(),
                0.001);
        assertEquals(
                10.00,
                data.path("categories")
                        .get(2)
                        .path("currentTotal")
                        .path("value")
                        .asDouble(),
                0.001);
    }

    @Test
    void customerConcentrationComputesSharesOverAllAttributedCustomersBeforeLimit() throws Exception {
        var first = mvc().perform(get("/api/reports/customers/concentration")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .param("currency", "USD")
                        .param("limit", "1")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(first.getResponse().getContentAsString()).path("data");

        assertEquals(2, data.path("customersConsidered").asInt());
        assertEquals(1, data.path("customersReturned").asInt());
        assertEquals(1, data.path("customersWithoutRevenue").asInt());
        assertEquals(1, data.path("invoicesWithoutCustomer").asInt());
        assertEquals(200.00, data.path("unlinkedRevenue").path("value").asDouble(), 0.001);
        assertEquals(2100.00, data.path("attributedRevenue").path("value").asDouble(), 0.001);
        assertEquals(61.90, data.path("top1Share").path("value").asDouble(), 0.001);
        assertEquals(100.00, data.path("top3Share").path("value").asDouble(), 0.001);
        assertEquals(5283.45, data.path("hhi").path("value").asDouble(), 0.01);
        assertEquals(1, data.path("rows").size());
        assertEquals("Acme", data.path("rows").get(0).path("customerName").asString());
    }

    @Test
    void receivablesAgingUsesSettledPaymentsAndKeepsNoDueDateSeparate() throws Exception {
        var response = mvc().perform(get("/api/reports/receivables/aging")
                        .param("asOf", "2026-11-15")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .param("currency", "USD")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(response.getResponse().getContentAsString()).path("data");

        assertEquals(1800.00, data.path("outstandingTotal").path("value").asDouble(), 0.001);
        assertEquals(1300.00, data.path("overdueTotal").path("value").asDouble(), 0.001);
        assertEquals(24.26, data.path("dsoDays").path("value").asDouble(), 0.01);
        assertEquals("PARTIAL", data.path("dsoDays").path("availability").asString());
        assertEquals(4, data.path("invoiceCount").asInt());
        assertEquals(1, data.path("invoicesWithoutDueDate").asInt());
        assertEquals(1, data.path("invoicesWithStatusPaymentMismatch").asInt());
        assertEquals(0, data.path("unresolvedPaymentStatusCount").asInt());
        assertEquals(
                1,
                data.path("completeness")
                        .path("sourceRowCounts")
                        .path("invalidEconomicSignInvoicesExcluded")
                        .asInt());

        assertEquals(6, data.path("buckets").size());
        assertEquals(
                300.00, bucket(data, "current").path("amount").path("value").asDouble(), 0.001);
        assertEquals(
                300.00, bucket(data, "days1To30").path("amount").path("value").asDouble(), 0.001);
        assertEquals(
                1000.00, bucket(data, "days31To60").path("amount").path("value").asDouble(), 0.001);
        assertEquals(
                0.00, bucket(data, "days61To90").path("amount").path("value").asDouble(), 0.001);
        assertEquals(0.00, bucket(data, "over90").path("amount").path("value").asDouble(), 0.001);
        assertEquals(
                200.00, bucket(data, "noDueDate").path("amount").path("value").asDouble(), 0.001);
    }

    @Test
    void monthlyFinancialsAddsExplicitTripMileageWithoutUsingLegacyLoadDistance() throws Exception {
        var response = mvc().perform(get("/api/reports/financials/monthly")
                        .param("year", "2026")
                        .param("month", "10")
                        .param("currency", "USD")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(response.getResponse().getContentAsString()).path("data");

        assertEquals(2300.00, data.path("totalRevenue").asDouble(), 0.001);
        assertEquals(160.00, data.path("approvedExpenses").asDouble(), 0.001);
        assertEquals("AVAILABLE", data.path("mileage").path("availability").asString());
        assertEquals(150.000, data.path("mileage").path("loadedMiles").asDouble(), 0.001);
        assertEquals(50.000, data.path("mileage").path("deadheadMiles").asDouble(), 0.001);
        assertEquals(220.000, data.path("mileage").path("totalMiles").asDouble(), 0.001);
        assertEquals(2, data.path("mileage").path("completedTripCount").asInt());
        assertEquals(0, data.path("mileage").path("excludedTripCount").asInt());
    }

    @Test
    void emptyPeriodReturnsRealZerosButUnavailableRatiosInsteadOfGuesses() throws Exception {
        var executive = mvc().perform(get("/api/reports/executive-summary")
                        .param("from", "2025-01-01")
                        .param("to", "2025-01-31")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(executive.getResponse().getContentAsString()).path("data");
        assertEquals(2, data.path("fleetSize").path("value").asInt());
        assertEquals(0.00, data.path("trucksWithLoadsPct").path("value").asDouble(), 0.001);
        assertEquals(
                "UNAVAILABLE",
                data.path("onTimeDeliveryPct").path("availability").asString());
        assertEquals(
                "UNAVAILABLE", data.path("loadedMilesPct").path("availability").asString());
        assertEquals(
                "NO_COMPLETED_TRIPS_IN_PERIOD",
                data.path("loadedMilesPct").path("reason").asString());

        var costs = mvc().perform(get("/api/reports/costs/by-category")
                        .param("from", "2025-01-01")
                        .param("to", "2025-01-31")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var costData = json.readTree(costs.getResponse().getContentAsString()).path("data");
        assertEquals(0.00, costData.path("totalCost").path("value").asDouble(), 0.001);
        assertEquals(
                "AVAILABLE", costData.path("totalCost").path("availability").asString());
        assertEquals(0, costData.path("categories").size());
        assertEquals(0, costData.path("maintenanceRecordCount").asInt());

        var concentration = mvc().perform(get("/api/reports/customers/concentration")
                        .param("from", "2025-01-01")
                        .param("to", "2025-01-31")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var concentrationData =
                json.readTree(concentration.getResponse().getContentAsString()).path("data");
        assertEquals(0.00, concentrationData.path("totalRevenue").path("value").asDouble(), 0.001);
        assertEquals(
                "UNAVAILABLE",
                concentrationData.path("attributedRevenue").path("availability").asString());
        assertEquals(
                "NON_POSITIVE_ATTRIBUTED_REVENUE",
                concentrationData.path("top1Share").path("reason").asString());
        assertEquals(0, concentrationData.path("customersConsidered").asInt());
        assertEquals(0, concentrationData.path("rows").size());
    }

    @Test
    void incompleteTripRowsAreExcludedAndReportedAsPartialMileage() throws Exception {
        var response = mvc().perform(get("/api/reports/financials/monthly")
                        .param("year", "2026")
                        .param("month", "11")
                        .param("currency", "USD")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        var mileage = json.readTree(response.getResponse().getContentAsString())
                .path("data")
                .path("mileage");

        assertEquals("PARTIAL", mileage.path("availability").asString());
        assertEquals(
                "TRIPS_MISSING_OR_INCONSISTENT_MILEAGE", mileage.path("reason").asString());
        assertEquals(40.000, mileage.path("loadedMiles").asDouble(), 0.001);
        assertEquals(5.000, mileage.path("deadheadMiles").asDouble(), 0.001);
        assertEquals(50.000, mileage.path("totalMiles").asDouble(), 0.001);
        assertEquals(2, mileage.path("completedTripCount").asInt());
        assertEquals(1, mileage.path("excludedTripCount").asInt());
    }

    @Test
    void containersFilterByCurrentTerminalAndPaginateServerSide() throws Exception {
        var response = mvc().perform(get("/api/containers")
                        .param("currentTerminalId", terminalA.toString())
                        .param("page", "1")
                        .param("pageSize", "1")
                        .param("orderBy", "number")
                        .param("descending", "false")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andReturn();
        var data = json.readTree(response.getResponse().getContentAsString()).path("data");

        assertEquals(2, data.path("totalItems").asInt());
        assertEquals(2, data.path("totalPages").asInt());
        assertEquals(1, data.path("currentPage").asInt());
        assertEquals(1, data.path("pageSize").asInt());
        assertTrue(data.path("hasNext").asBoolean());
        assertEquals(1, data.path("items").size());
        var item = data.path("items").get(0);
        assertEquals("CNT00000001", item.path("number").asString());
        assertEquals(terminalA.toString(), item.path("currentTerminalId").asString());
        assertEquals("40GP", item.path("isoType").asString());
        assertEquals("available", item.path("status").asString());
        assertFalse(item.path("isLaden").asBoolean());
        assertEquals(1000.00, item.path("grossWeight").asDouble(), 0.001);

        var all = mvc().perform(get("/api/containers")
                        .param("page", "1")
                        .param("pageSize", "20")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(
                4,
                json.readTree(all.getResponse().getContentAsString())
                        .path("data")
                        .path("totalItems")
                        .asInt());

        mvc().perform(get("/api/containers")
                        .param("currentTerminalId", UUID.randomUUID().toString())
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isNotFound());
        mvc().perform(get("/api/containers")
                        .param("orderBy", "notAColumn")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void newEndpointsEnforceAuthenticationAndRoleBoundaries() throws Exception {
        String[] protectedPaths = {
            "/api/reports/executive-summary?from=2026-10-01&to=2026-10-31",
            "/api/reports/costs/by-category?from=2026-10-01&to=2026-10-31",
            "/api/reports/customers/concentration?from=2026-10-01&to=2026-10-31",
            "/api/reports/receivables/aging?asOf=2026-11-15",
            "/api/containers"
        };
        for (String path : protectedPaths) {
            mvc().perform(get(path)).andExpect(status().isUnauthorized());
            mvc().perform(get(path).with(user("driver").roles("DRIVER"))).andExpect(status().isForbidden());
        }

        // Operational reports are readable by dispatch; financial reports are not.
        mvc().perform(get("/api/reports/operations/on-time-delivery")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc().perform(get("/api/reports/executive-summary")
                        .param("from", "2026-10-01")
                        .param("to", "2026-10-31")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());
    }

    private JsonNode bucket(JsonNode data, String id) {
        for (var bucket : data.path("buckets")) {
            if (id.equals(bucket.path("id").asString())) {
                return bucket;
            }
        }
        throw new AssertionError("Missing bucket " + id);
    }

    private void insertTruck(UUID id, String number) {
        jdbc.update("""
                INSERT INTO trucks(id,number,type,vehicle_capacity,status,is_hazmat_placarded,
                                   adr_equipment_allowed_classes,adr_equipment_is_adr_certified)
                VALUES (?,?,'SEMI',1,'ACTIVE',false,'',false)
                """, id, number);
    }

    private UUID invoice(UUID customerId, String status, String amount, String createdAt, String dueDate) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO invoices(id,type,status,due_date,customer_id,created_at,
                                     subtotal_amount,subtotal_currency,tax_total_amount,tax_total_currency,
                                     total_amount,total_currency)
                VALUES (?,'FREIGHT',?,?,?,?,?,'USD',0,'USD',?,'USD')
                """,
                id,
                status,
                dueDate == null ? null : OffsetDateTime.parse(dueDate),
                customerId,
                OffsetDateTime.parse(createdAt),
                new BigDecimal(amount),
                new BigDecimal(amount));
        return id;
    }

    private void payment(UUID invoiceId, String amount, String status) {
        // V38 only admits PENDING inserts so that every new command has an
        // idempotency key and audit event. Pre-V38 settled rows remain readable;
        // reproduce that legacy shape directly in the disposable test database.
        jdbc.execute("ALTER TABLE payments DISABLE TRIGGER USER");
        try {
            jdbc.update(
                    """
                    INSERT INTO payments(id,status,invoice_id,amount_amount,amount_currency,
                                         billing_address_line1,billing_address_city,billing_address_state,
                                         billing_address_zip_code,billing_address_country,created_at)
                    VALUES (?,?,?,?,'USD','Address','City','State','00000','US',?)
                    """,
                    UUID.randomUUID(),
                    status,
                    invoiceId,
                    new BigDecimal(amount),
                    OffsetDateTime.parse("2026-10-07T10:00:00Z"));
        } finally {
            jdbc.execute("ALTER TABLE payments ENABLE TRIGGER USER");
        }
    }

    private void expense(String category, String amount, String date, UUID truckId, UUID secondTruckId) {
        jdbc.update(
                """
                INSERT INTO expenses(id,type,status,expense_date,amount_amount,amount_currency,category,
                                     truck_id,truck_expense_truck_id)
                VALUES (?,?,'APPROVED',?,?,'USD',?,?,?)
                """,
                UUID.randomUUID(),
                category,
                OffsetDateTime.parse(date),
                new BigDecimal(amount),
                category,
                truckId,
                secondTruckId);
    }

    private void trip(
            UUID truckId, String dispatchedAt, String completedAt, String loaded, String empty, String actual) {
        jdbc.update(
                """
                INSERT INTO trips(id,name,total_distance,status,truck_id,dispatched_at,completed_at,
                                  loaded_miles,empty_miles,actual_distance_miles)
                VALUES (?,?,1000,'COMPLETED',?,?,?,?,?,?)
                """,
                UUID.randomUUID(),
                "exec-trip-" + UUID.randomUUID(),
                truckId,
                OffsetDateTime.parse(dispatchedAt),
                OffsetDateTime.parse(completedAt),
                loaded == null ? null : new BigDecimal(loaded),
                empty == null ? null : new BigDecimal(empty),
                actual == null ? null : new BigDecimal(actual));
    }

    private void load(UUID customerId, String pickedUpAt, String dueAt, String deliveredAt) {
        jdbc.update("""
                INSERT INTO loads(id,name,type,status,distance,is_in_proximity,customer_id,source,is_hazmat,
                                  delivery_cost_amount,delivery_cost_currency,
                                  destination_address_city,destination_address_country,destination_address_line1,
                                  destination_address_state,destination_address_zip_code,
                                  destination_location_latitude,destination_location_longitude,
                                  origin_address_city,origin_address_country,origin_address_line1,
                                  origin_address_state,origin_address_zip_code,
                                  origin_location_latitude,origin_location_longitude,
                                  picked_up_at,requested_delivery_date,delivered_at)
                VALUES (?,'exec-load','FTL','DELIVERED',0,false,?,'MANUAL',false,0,'USD',
                        'City','US','Address','TX','00000',0,0,'City','US','Address','TX','00000',0,0,?,?,?)
                """, UUID.randomUUID(), customerId, instant(pickedUpAt), instant(dueAt), instant(deliveredAt));
    }

    private OffsetDateTime instant(String value) {
        return value == null ? null : OffsetDateTime.parse(value);
    }

    private UUID terminal(String code, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO terminals(id,name,code,country_code,type,address_city,address_country,
                                      address_line1,address_state,address_zip_code)
                VALUES (?,?,?,'US','PORT','City','US','Line 1','State','00000')
                """, id, name, code);
        return id;
    }

    private void container(String number, UUID terminalId, String isoType, String status) {
        jdbc.update("""
                INSERT INTO containers(id,number,iso_type,is_laden,gross_weight,status,current_terminal_id)
                VALUES (?,?,?,false,1000.00,?,?)
                """, UUID.randomUUID(), number, isoType, status, terminalId);
    }
}
