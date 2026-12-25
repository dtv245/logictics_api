package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.integration.lark.auth.InternalTokenService;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantRoutingDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Trip stop planning, load ETA and load exceptions over HTTP against PostgreSQL. */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=false",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false",
            "app.routing.base-url=",
            "ai.dispatch.approval-enabled=true"
        })
@Import(CurrentUserApiPostgresTest.Tenants.class)
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*codex_.*")
class TripPlanningPostgresTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    TenantRoutingDataSource routing;

    @Autowired
    InternalTokenService tokens;

    private final JsonMapper json = JsonMapper.builder().build();
    private UUID actor;
    private String email;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private JdbcTemplate db() {
        return new JdbcTemplate(routing.getRegisteredDataSource("identity-a").orElseThrow());
    }

    private String token() {
        if (actor == null) {
            actor = UUID.randomUUID();
            email = actor + "@plan.test";
            db().update(
                            "insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)"
                                    + " values (?,?,'Plan','Dispatcher','HOURLY','ACTIVE',now(),0,'USD')",
                            actor,
                            email);
        }
        return "Bearer "
                + tokens.createInternalToken("fixture", email, "identity-a", List.of("ADMIN"), "Plan fixture", actor);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", token());
        if (body != null) request.contentType("application/json").content(json.writeValueAsString(body));
        return mvc().perform(request);
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("data");
    }

    private UUID createLoad(String name) throws Exception {
        return UUID.fromString(data(send(post("/api/loads"), loadBody(name)).andExpect(status().isCreated()))
                .get("id")
                .asString());
    }

    private ObjectNode loadBody(String name) {
        UUID customer = UUID.randomUUID();
        db().update(
                        "insert into customers(id,name,status,is_vat_exempt) values (?,'Plan customer','ACTIVE',false)",
                        customer);
        return json.createObjectNode()
                .put("name", name)
                .put("type", "FTL")
                .put("status", "OPEN")
                .put("distance", 240.0)
                .put("isInProximity", false)
                .put("customerId", customer.toString())
                .put("source", "MANUAL")
                .put("isHazmat", false)
                .put("deliveryCostAmount", 0)
                .put("deliveryCostCurrency", "USD")
                .put("requestedPickupDate", "2027-01-05T08:00:00Z")
                .put("requestedDeliveryDate", "2027-01-06T18:00:00Z")
                .put("originAddressLine1", "1 Origin St")
                .put("originAddressCity", "Dallas")
                .put("originAddressState", "TX")
                .put("originAddressZipCode", "75001")
                .put("originAddressCountry", "US")
                .put("originLocationLatitude", 32.9)
                .put("originLocationLongitude", -96.8)
                .put("destinationAddressLine1", "9 Dest Ave")
                .put("destinationAddressCity", "Houston")
                .put("destinationAddressState", "TX")
                .put("destinationAddressZipCode", "77001")
                .put("destinationAddressCountry", "US")
                .put("destinationLocationLatitude", 29.7)
                .put("destinationLocationLongitude", -95.3);
    }

    private JsonNode createTrip() throws Exception {
        return data(send(post("/api/trips"), tripBody("PLANNED", null)).andExpect(status().isCreated()));
    }

    private ObjectNode tripBody(String status, UUID truck) {
        return json.createObjectNode()
                .put("name", "Plan trip")
                .put("totalDistance", 0.0)
                .put("status", status)
                .put("truckId", truck == null ? null : truck.toString());
    }

    private UUID createTruck(int capacityKg) {
        UUID id = UUID.randomUUID();
        db().update(
                        "insert into trucks(id,number,type,vehicle_capacity,status,is_hazmat_placarded,"
                                + "adr_equipment_allowed_classes,adr_equipment_is_adr_certified,main_driver_id)"
                                + " values (?,?,'SEMI_TRUCK',?,'AVAILABLE',false,'',false,?)",
                        id,
                        id.toString(),
                        capacityKg,
                        actor);
        return id;
    }

    /** What is stored, so that it also proves the change was committed. */
    private void assertLoad(UUID load, String status, UUID truck) {
        assertEquals(
                status + " " + truck,
                db().queryForObject(
                                "select status || ' ' || coalesce(assigned_truck_id::text, 'null') from loads where id=?",
                                String.class,
                                load));
    }

    private ResultActions updateTrip(JsonNode trip, String status, UUID truck) throws Exception {
        String id = trip.get("id").asString();
        Long version = db().queryForObject("select version from trips where id=?::uuid", Long.class, id);
        return send(put("/api/trips/" + id), tripBody(status, truck).put("expectedVersion", version));
    }

    private ResultActions attach(JsonNode trip, UUID load) throws Exception {
        String id = trip.get("id").asString();
        Long version = db().queryForObject("select version from trips where id=?::uuid", Long.class, id);
        return send(
                post("/api/trips/" + id + "/loads"),
                json.createObjectNode().put("loadId", load.toString()).put("expectedVersion", version));
    }

    private ResultActions approveSuggestion(UUID load, UUID truck) throws Exception {
        UUID session = UUID.randomUUID(), decision = UUID.randomUUID();
        db().update(
                        "insert into ai_dispatch_sessions(id,mode,status,started_at,input_tokens_used,output_tokens_used,"
                                + "cache_read_tokens,cache_creation_tokens,estimated_cost_usd,decision_count,is_overage,tenant_id)"
                                + " values (?,'MANUAL','COMPLETED',now(),0,0,0,0,0,1,false,'identity-a')",
                        session);
        db().update(
                        "insert into ai_dispatch_decisions(id,session_id,type,status,reasoning,load_id,truck_id,created_at,tenant_id)"
                                + " values (?,?,'ASSIGN_TRUCK','Suggested','Nearest truck',?,?,now(),'identity-a')",
                        decision,
                        session,
                        load,
                        truck);
        return send(post("/api/ai/dispatch/decisions/" + decision + "/approve"), null);
    }

    private static List<String> ids(JsonNode plan) {
        List<String> ids = new ArrayList<>();
        plan.get("stops").forEach(stop -> ids.add(stop.get("id").asString()));
        return ids;
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void attachReorderAndDetachKeepStopsAndTheTripVersionConsistent() throws Exception {
        UUID first = createLoad("Plan load A"), second = createLoad("Plan load B");
        JsonNode trip = createTrip();
        String tripId = trip.get("id").asString();
        long version = trip.get("version").asLong();

        JsonNode plan = data(send(
                        post("/api/trips/" + tripId + "/loads"),
                        json.createObjectNode().put("loadId", first.toString()).put("expectedVersion", version))
                .andExpect(status().isCreated()));
        assertEquals(version + 1, plan.get("tripVersion").asLong());
        assertEquals(
                List.of("PICKUP", "DELIVERY"),
                List.of(
                        plan.get("stops").get(0).get("type").asString(),
                        plan.get("stops").get(1).get("type").asString()));
        assertEquals("Houston", plan.get("stops").get(1).get("addressCity").asString());
        assertEquals(
                version + 1, db().queryForObject("select version from trips where id=?::uuid", Long.class, tripId));

        send(
                        post("/api/trips/" + tripId + "/loads"),
                        json.createObjectNode().put("loadId", second.toString()).put("expectedVersion", version))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        send(
                        post("/api/trips/" + tripId + "/loads"),
                        json.createObjectNode().put("loadId", first.toString()).put("expectedVersion", version + 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOAD_ALREADY_ON_TRIP"));
        plan = data(send(
                        post("/api/trips/" + tripId + "/loads"),
                        json.createObjectNode().put("loadId", second.toString()).put("expectedVersion", version + 1))
                .andExpect(status().isCreated()));
        List<String> stops = ids(plan);
        assertEquals(4, stops.size());

        List<String> reordered = List.of(stops.get(2), stops.get(0), stops.get(1), stops.get(3));
        ObjectNode order = json.createObjectNode()
                .put("expectedVersion", plan.get("tripVersion").asLong());
        reordered.forEach(order.putArray("stopIds")::add);
        plan = data(send(put("/api/trips/" + tripId + "/stops/order"), order).andExpect(status().isOk()));
        assertEquals(reordered, ids(plan));
        assertEquals(version + 3, plan.get("tripVersion").asLong());
        assertEquals(
                reordered,
                db().queryForList(
                                "select id::text from trip_stops where trip_id=?::uuid order by \"order\"",
                                String.class,
                                tripId));
        send(put("/api/trips/" + tripId + "/stops/order"), order)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        plan = data(
                send(delete("/api/trips/" + tripId + "/loads/" + second + "?expectedVersion=" + (version + 3)), null)
                        .andExpect(status().isOk()));
        assertEquals(List.of(stops.get(0), stops.get(1)), ids(plan));
        assertEquals(
                List.of(1, 2),
                db().queryForList(
                                "select \"order\" from trip_stops where trip_id=?::uuid order by \"order\"",
                                Integer.class,
                                tripId));
        assertEquals(0, db().queryForObject("select count(*) from trip_stops where load_id=?", Integer.class, second));

        JsonNode eta = data(send(get("/api/loads/" + first + "/eta"), null).andExpect(status().isOk()));
        assertFalse(eta.get("available").asBoolean());
        assertEquals(
                "ROUTE_PROVIDER_NOT_CONFIGURED", eta.get("unavailableReason").asString());
        assertEquals(tripId, eta.get("tripId").asString());
        JsonNode offTrip = data(send(get("/api/loads/" + second + "/eta"), null).andExpect(status().isOk()));
        assertEquals("LOAD_NOT_ON_TRIP", offTrip.get("unavailableReason").asString());
        send(get("/api/trips/" + tripId + "/eta"), null).andExpect(status().isServiceUnavailable());
    }

    @Test
    void theTripDecidesTheTruckAndStatusOfItsLoads() throws Exception {
        UUID first = createLoad("Truck load A"), second = createLoad("Truck load B");
        UUID truck = createTruck(20_000), spare = createTruck(20_000), small = createTruck(1_000);
        db().update("update loads set weight_lbs=11023.11 where id=?", first); // 5 t

        send(post("/api/loads"), loadBody("Truck load C").put("assignedTruckId", truck.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("LOAD_TRUCK_SET_BY_TRIP"));

        // One truck, two loads: a trip carries as many as fit.
        JsonNode trip = createTrip();
        updateTrip(trip, "PLANNED", truck).andExpect(status().isOk());
        attach(trip, first).andExpect(status().isCreated());
        attach(trip, second).andExpect(status().isCreated());
        assertLoad(first, "ASSIGNED", truck);
        assertLoad(second, "ASSIGNED", truck);

        updateTrip(trip, "PLANNED", small)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRUCK_CAPACITY_EXCEEDED"))
                .andExpect(jsonPath("$.params.weightKg").value(5000.0))
                .andExpect(jsonPath("$.params.capacityKg").value(1000));
        assertLoad(first, "ASSIGNED", truck);
        updateTrip(trip, "PLANNED", spare).andExpect(status().isOk());
        assertLoad(first, "ASSIGNED", spare);
        assertLoad(second, "ASSIGNED", spare);

        Long version = db().queryForObject(
                        "select version from trips where id=?::uuid",
                        Long.class,
                        trip.get("id").asString());
        send(
                        delete("/api/trips/" + trip.get("id").asString() + "/loads/" + second + "?expectedVersion="
                                + version),
                        null)
                .andExpect(status().isOk());
        assertLoad(second, "DRAFT", null);

        updateTrip(trip, "CANCELLED", spare).andExpect(status().isOk());
        assertLoad(first, "DRAFT", null);
    }

    @Test
    void anApprovedSuggestionPutsTheLoadOnATripOfTheTruck() throws Exception {
        UUID first = createLoad("Suggested A"), second = createLoad("Suggested B"), third = createLoad("Suggested C");
        UUID truck = createTruck(20_000), other = createTruck(20_000);
        db().update(
                        "insert into driver_hos_statuses(id,employee_id,provider_type,current_duty_status,status_changed_at,"
                                + "driving_minutes_remaining,on_duty_minutes_remaining,cycle_minutes_remaining,"
                                + "is_in_violation,last_updated_at) values (?,?,'MANUAL','OFF_DUTY',now(),600,800,4000,false,now())",
                        UUID.randomUUID(),
                        actor);

        String trip = data(approveSuggestion(first, truck).andExpect(status().isOk()))
                .get("tripId")
                .asString();
        assertLoad(first, "ASSIGNED", truck);
        assertEquals(
                "PLANNED Suggested A 240",
                db().queryForObject(
                                "select status || ' ' || name || ' ' || total_distance::int from trips where id=?::uuid",
                                String.class,
                                trip));
        // The same days, the same truck: the same trip.
        assertEquals(
                trip,
                data(approveSuggestion(second, truck).andExpect(status().isOk()))
                        .get("tripId")
                        .asString());
        assertEquals(
                4, db().queryForObject("select count(*) from trip_stops where trip_id=?::uuid", Integer.class, trip));

        // The driver is needed on that trip, so not with another truck; and the truck is not free once it left.
        db().update(
                        "insert into trip_driver_assignments(id,trip_id,driver_id,assignment_type,effective_from)"
                                + " values (?,?::uuid,?,'PRIMARY','2027-01-05T00:00:00Z')",
                        UUID.randomUUID(),
                        trip,
                        actor);
        approveSuggestion(third, other)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FEASIBILITY_FAILED"));
        db().update("update trips set status='ACTIVE' where id=?::uuid", trip);
        approveSuggestion(third, truck).andExpect(status().isConflict());
        assertLoad(third, "OPEN", null);

        // Its own trip still needs a truck, so that trip gets it.
        JsonNode own = createTrip();
        attach(own, third).andExpect(status().isCreated());
        assertLoad(third, "ASSIGNED", null);
        db().update("update trips set status='COMPLETED' where id=?::uuid", trip);
        assertEquals(
                own.get("id").asString(),
                data(approveSuggestion(third, other).andExpect(status().isOk()))
                        .get("tripId")
                        .asString());
        assertLoad(third, "ASSIGNED", other);
    }

    @Test
    void exceptionsAreReportedByTheCallerAndResolvedOnce() throws Exception {
        UUID load = createLoad("Plan load C");

        JsonNode reported = data(send(
                        post("/api/loads/" + load + "/exceptions"),
                        json.createObjectNode().put("type", "breakdown").put("reason", "Flat tyre on I-45"))
                .andExpect(status().isCreated()));
        assertEquals("BREAKDOWN", reported.get("type").asString());
        assertEquals("Plan Dispatcher", reported.get("reportedByName").asString());
        assertEquals(actor.toString(), reported.get("reportedById").asString());
        String id = reported.get("id").asString();

        send(
                        post("/api/loads/" + load + "/exceptions"),
                        json.createObjectNode().put("type", "ALIEN").put("reason", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENUM_VALUE_INVALID"));

        JsonNode resolved = data(send(
                        post("/api/loads/" + load + "/exceptions/" + id + "/resolve"),
                        json.createObjectNode().put("resolution", "Tyre replaced"))
                .andExpect(status().isOk()));
        assertTrue(resolved.get("resolved").asBoolean());
        send(
                        post("/api/loads/" + load + "/exceptions/" + id + "/resolve"),
                        json.createObjectNode().put("resolution", "again"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EXCEPTION_ALREADY_RESOLVED"));

        JsonNode open = data(send(get("/api/loads/" + load + "/exceptions?status=OPEN"), null)
                .andExpect(status().isOk()));
        assertEquals(0, open.size());
        JsonNode all =
                data(send(get("/api/loads/" + load + "/exceptions"), null).andExpect(status().isOk()));
        assertEquals(1, all.size());
        assertEquals("Tyre replaced", all.get(0).get("resolution").asString());
    }
}
