package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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

/** API and PostgreSQL query contract using a disposable PostgreSQL 16 database. */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false"
        })
class LoadOperationalReadPostgresTest {

    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("load_operational_read_test");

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

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
    }

    @Test
    void riskAndUnassignedEndpointsReadCurrentTenantRowsAndEnforceAuthentication() throws Exception {
        UUID customerId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO customers(id,name,status,is_vat_exempt) VALUES (?,?,'ACTIVE',false)",
                customerId,
                "Operational read fixture");
        UUID truckId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO trucks(id,number,type,vehicle_capacity,status,is_hazmat_placarded,
                                   adr_equipment_allowed_classes,adr_equipment_is_adr_certified)
                VALUES (?,?,'SEMI',1,'ACTIVE',false,'',false)
                """, truckId, "dispatch-read-" + truckId);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        List<UUID> ids = new ArrayList<>();
        UUID pickupOverdue =
                load(customerId, "risk-pickup", now.minusHours(3), now.plusDays(1), null, null, null, null);
        UUID deliveryOverdue = load(
                customerId, "risk-delivery", now.minusDays(2), now.minusHours(2), now.minusDays(1), null, null, null);
        UUID openException =
                load(customerId, "risk-exception", now.plusDays(1), now.plusDays(2), null, null, null, null);
        UUID resolvedException =
                load(customerId, "resolved-exception", now.plusDays(1), now.plusDays(2), null, null, null, null);
        UUID delivered =
                load(customerId, "delivered", now.minusDays(3), now.minusDays(2), null, now.minusDays(1), null, null);
        UUID cancelled =
                load(customerId, "cancelled", now.minusDays(3), now.minusDays(2), null, null, now.minusDays(1), null);
        UUID assigned = load(customerId, "assigned", now.plusDays(1), now.plusDays(2), null, null, null, truckId);
        UUID completed =
                load(customerId, "completed", now.plusDays(1), now.plusDays(2), null, null, null, null, "COMPLETED");
        ids.addAll(List.of(
                pickupOverdue,
                deliveryOverdue,
                openException,
                resolvedException,
                delivered,
                cancelled,
                assigned,
                completed));

        addException(openException, false);
        addException(resolvedException, true);

        mvc().perform(get("/api/loads/dispatch-board/risk")).andExpect(status().isUnauthorized());

        var riskResponse = mvc().perform(get("/api/loads/dispatch-board/risk")
                        .param("page", "1")
                        .param("pageSize", "20")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andReturn();
        var riskJson = json.readTree(riskResponse.getResponse().getContentAsString());
        var riskItems = riskJson.path("data").path("items");
        assertEquals(3, riskJson.path("data").path("totalItems").asInt());
        assertEquals(3, riskItems.size());

        Set<UUID> actualRiskIds = new HashSet<>();
        for (var item : riskItems)
            actualRiskIds.add(UUID.fromString(item.path("load").path("id").asString()));
        assertEquals(Set.of(pickupOverdue, deliveryOverdue, openException), actualRiskIds);
        assertFalse(actualRiskIds.contains(resolvedException));
        assertFalse(actualRiskIds.contains(delivered));
        assertFalse(actualRiskIds.contains(cancelled));

        assertEquals(Set.of("PICKUP_OVERDUE"), reasonCodes(riskItems, pickupOverdue));
        assertEquals(Set.of("DELIVERY_OVERDUE"), reasonCodes(riskItems, deliveryOverdue));
        assertEquals(Set.of("OPEN_EXCEPTION"), reasonCodes(riskItems, openException));

        var unassignedResponse = mvc().perform(get("/api/loads/dispatch-board/unassigned")
                        .param("page", "1")
                        .param("pageSize", "20")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andReturn();
        var unassignedJson = json.readTree(unassignedResponse.getResponse().getContentAsString());
        assertEquals(4, unassignedJson.path("data").path("totalItems").asInt());
        var unassignedItems = unassignedJson.path("data").path("items");
        Set<UUID> actualUnassignedIds = new HashSet<>();
        for (var item : unassignedItems)
            actualUnassignedIds.add(UUID.fromString(item.path("id").asString()));
        assertTrue(actualUnassignedIds.containsAll(
                List.of(pickupOverdue, deliveryOverdue, openException, resolvedException)));
        assertFalse(actualUnassignedIds.contains(delivered));
        assertFalse(actualUnassignedIds.contains(cancelled));
        assertFalse(actualUnassignedIds.contains(completed));
        assertFalse(actualUnassignedIds.contains(assigned));
    }

    private Set<String> reasonCodes(JsonNode items, UUID loadId) {
        for (var item : items) {
            if (loadId.toString().equals(item.path("load").path("id").asString())) {
                Set<String> codes = new HashSet<>();
                for (var reason : item.path("riskReasons"))
                    codes.add(reason.path("code").asString());
                return codes;
            }
        }
        return Set.of();
    }

    private UUID load(
            UUID customerId,
            String name,
            OffsetDateTime pickup,
            OffsetDateTime delivery,
            OffsetDateTime pickedUpAt,
            OffsetDateTime deliveredAt,
            OffsetDateTime cancelledAt,
            UUID assignedTruckId) {
        return load(customerId, name, pickup, delivery, pickedUpAt, deliveredAt, cancelledAt, assignedTruckId, "OPEN");
    }

    private UUID load(
            UUID customerId,
            String name,
            OffsetDateTime pickup,
            OffsetDateTime delivery,
            OffsetDateTime pickedUpAt,
            OffsetDateTime deliveredAt,
            OffsetDateTime cancelledAt,
            UUID assignedTruckId,
            String status) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO loads(
                    id,name,type,status,distance,is_in_proximity,customer_id,source,is_hazmat,
                    delivery_cost_amount,delivery_cost_currency,
                    destination_address_city,destination_address_country,destination_address_line1,
                    destination_address_state,destination_address_zip_code,destination_location_latitude,
                    destination_location_longitude,origin_address_city,origin_address_country,
                    origin_address_line1,origin_address_state,origin_address_zip_code,
                    origin_location_latitude,origin_location_longitude,requested_pickup_date,
                    requested_delivery_date,picked_up_at,delivered_at,cancelled_at,assigned_truck_id
                ) VALUES (
                    ?,?,'FTL',?,1,false,?,'MANUAL',false,0,'USD',
                    'Dest','US','Destination','TX','00000',0,0,'Origin','US','Origin','TX','00000',0,0,
                    ?,?,?,?,?,?
                )
                """,
                id,
                name + "-" + id,
                status,
                customerId,
                pickup,
                delivery,
                pickedUpAt,
                deliveredAt,
                cancelledAt,
                assignedTruckId);
        return id;
    }

    private void addException(UUID loadId, boolean resolved) {
        jdbc.update(
                """
                INSERT INTO load_exceptions(id,load_id,type,reason,occurred_at,resolved_at,reported_by_id,reported_by_name)
                VALUES (?,?, 'SERVICE_DELAY', 'Fixture exception reason', now(), ?, ?, 'Test reporter')
                """,
                UUID.randomUUID(),
                loadId,
                resolved ? OffsetDateTime.now(ZoneOffset.UTC) : null,
                UUID.randomUUID());
    }
}
