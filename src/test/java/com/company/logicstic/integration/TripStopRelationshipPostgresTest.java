package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;

/** Isolated V1-V54 schema proof for the current TripStop FK cardinalities. */
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*codex_.*")
class TripStopRelationshipPostgresTest {
    private static JdbcTemplate jdbc;
    private static String database;

    @BeforeAll
    static void createIsolatedV54Database() throws Exception {
        String url = System.getenv("TASK_DB_URL");
        URI uri = URI.create(url.substring("jdbc:".length()));
        if (!List.of("127.0.0.1", "localhost", "::1").contains(uri.getHost())) {
            throw new IllegalStateException("Task 02 tests require a loopback disposable PostgreSQL host");
        }
        String baseName = uri.getPath().substring(1);
        if (!baseName.matches("codex_[a-z0-9_]+")) {
            throw new IllegalStateException("Task 02 tests require a codex_* disposable database");
        }

        PGSimpleDataSource admin = source(url, System.getenv("TASK_DB_USER"), System.getenv("TASK_DB_PASSWORD"));
        database = "codex_task02_relationship_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(admin).execute("create database " + database);

        PGSimpleDataSource isolated = source(url, System.getenv("TASK_DB_USER"), System.getenv("TASK_DB_PASSWORD"));
        isolated.setDatabaseName(database);
        Flyway flyway = Flyway.configure()
                .dataSource(isolated)
                .locations("classpath:db/migration/tenant")
                .target("54")
                .load();
        flyway.migrate();
        assertTrue(flyway.validateWithResult().validationSuccessful);
        jdbc = new JdbcTemplate(isolated);
        assertEquals(
                "54",
                jdbc.queryForObject(
                        "select version from flyway_schema_history order by installed_rank desc limit 1",
                        String.class));
    }

    private static PGSimpleDataSource source(String url, String user, String password) {
        if (user == null || user.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException("Explicit disposable PostgreSQL test credentials are required");
        }
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setURL(url);
        source.setUser(user);
        source.setPassword(password);
        return source;
    }

    @Test
    void twoLoadsCanBeRepresentedByDistinctStopsOnOneTrip() {
        UUID customer = createCustomer();
        UUID firstLoad = createLoad(customer, "first load");
        UUID secondLoad = createLoad(customer, "second load");
        UUID trip = createTrip("two loads one trip");
        createStop(trip, firstLoad, 1, "PICKUP");
        createStop(trip, secondLoad, 2, "DELIVERY");

        List<StopLink> links = jdbc.query(
                "select id,trip_id,load_id,\"order\" from trip_stops where trip_id=? order by \"order\"",
                (rs, row) -> new StopLink(
                        rs.getObject("id", UUID.class),
                        rs.getObject("trip_id", UUID.class),
                        rs.getObject("load_id", UUID.class),
                        rs.getInt("order")),
                trip);
        assertEquals(2, links.size());
        assertEquals(2, links.stream().map(StopLink::id).distinct().count());
        assertEquals(
                List.of(firstLoad, secondLoad),
                links.stream().map(StopLink::loadId).toList());
        assertTrue(links.stream().allMatch(link -> trip.equals(link.tripId())));
        assertEquals(List.of(1, 2), links.stream().map(StopLink::order).toList());
    }

    @Test
    void oneLoadCanBeLinkedToStopsOnTwoTripsWithoutLosingEitherTripLink() {
        UUID load = createLoad(createCustomer(), "multi trip load");
        UUID firstTrip = createTrip("first trip");
        UUID secondTrip = createTrip("second trip");
        createStop(firstTrip, load, 1, "DELIVERY");
        createStop(secondTrip, load, 1, "PICKUP");

        List<StopLink> links = jdbc.query(
                "select id,trip_id,load_id,\"order\" from trip_stops where load_id=? order by trip_id",
                (rs, row) -> new StopLink(
                        rs.getObject("id", UUID.class),
                        rs.getObject("trip_id", UUID.class),
                        rs.getObject("load_id", UUID.class),
                        rs.getInt("order")),
                load);
        assertEquals(2, links.size());
        assertEquals(2, links.stream().map(StopLink::id).distinct().count());
        assertEquals(
                Set.of(firstTrip, secondTrip),
                links.stream().map(StopLink::tripId).collect(Collectors.toSet()));
        assertTrue(links.stream().allMatch(link -> load.equals(link.loadId())));
    }

    @Test
    void persistedStopOrderCanBeSwappedUsingTemporaryOrderValue() {
        UUID customer = createCustomer();
        UUID firstLoad = createLoad(customer, "before reorder");
        UUID secondLoad = createLoad(customer, "after reorder");
        UUID trip = createTrip("reorder trip");
        UUID firstStop = createStop(trip, firstLoad, 1, "PICKUP");
        UUID secondStop = createStop(trip, secondLoad, 2, "DELIVERY");

        jdbc.update("update trip_stops set \"order\"=0 where id=?", firstStop);
        jdbc.update("update trip_stops set \"order\"=1 where id=?", secondStop);
        jdbc.update("update trip_stops set \"order\"=2 where id=?", firstStop);

        List<UUID> orderedLoads = jdbc.query(
                "select load_id from trip_stops where trip_id=? order by \"order\"",
                (rs, row) -> rs.getObject(1, UUID.class),
                trip);
        assertEquals(List.of(secondLoad, firstLoad), orderedLoads);
        assertEquals(2, jdbc.queryForObject("select count(*) from trip_stops where trip_id=?", Integer.class, trip));
    }

    private static UUID createCustomer() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into customers(id,name,status,is_vat_exempt) values (?,?,'ACTIVE',false)", id, "TASK-02 " + id);
        return id;
    }

    private static UUID createLoad(UUID customer, String label) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into loads(id,name,type,status,distance,is_in_proximity,customer_id,source,is_hazmat,
                    delivery_cost_amount,delivery_cost_currency,
                    destination_address_city,destination_address_country,destination_address_line1,
                    destination_address_state,destination_address_zip_code,destination_location_latitude,destination_location_longitude,
                    origin_address_city,origin_address_country,origin_address_line1,origin_address_state,
                    origin_address_zip_code,origin_location_latitude,origin_location_longitude)
                values (?,?,'FTL','DRAFT',1,false,?,'MANUAL',false,0,'USD',
                    'City','US','Destination','ST','00000',1,1,'City','US','Origin','ST','00000',2,2)
                """, id, "TASK-02 " + label, customer);
        return id;
    }

    private static UUID createTrip(String label) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into trips(id,name,total_distance,status) values (?,?,0,'PLANNED')", id, "TASK-02 " + label);
        return id;
    }

    private static UUID createStop(UUID trip, UUID load, int order, String type) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into trip_stops(id,type,trip_id,\"order\",load_id,address_city,address_country,
                    address_line1,address_state,address_zip_code,location_latitude,location_longitude,status)
                values (?,?,?,?,?,'City','US','Test address','ST','00000',1,2,'PENDING')
                """, id, type, trip, order, load);
        return id;
    }

    private record StopLink(UUID id, UUID tripId, UUID loadId, int order) {}
}
