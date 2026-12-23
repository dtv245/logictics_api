package com.company.logicstic.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the actual V71 SQL against a disposable PostgreSQL instance holding only the columns it reads. */
class LoadTruckMigrationPostgresTest {
    private static final String MIGRATION = "/db/migration/tenant/V71__give_loads_the_truck_of_their_trip.sql";
    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("load_truck_test");
    private static final UUID TRUCK = UUID.randomUUID();
    private static final UUID OTHER_TRUCK = UUID.randomUUID();

    private static JdbcTemplate jdbc;
    private static int trips;

    @BeforeAll
    static void startDatabase() {
        DATABASE.start();
        jdbc = new JdbcTemplate(
                new DriverManagerDataSource(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword()));
        jdbc.execute("CREATE TABLE loads (id uuid PRIMARY KEY, status text, assigned_truck_id uuid, version bigint)");
        jdbc.execute("CREATE TABLE trips (id uuid PRIMARY KEY, \"number\" bigint, status text, truck_id uuid)");
        jdbc.execute("CREATE TABLE trip_stops (trip_id uuid, load_id uuid)");
    }

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @Test
    void loadsOnOpenTripsFollowTheirTripAndTheOthersStayAsTheyAre() throws Exception {
        UUID waiting = load("OPEN", null);
        onTrip(waiting, "PLANNED", TRUCK);
        UUID moving = load("IN_TRANSIT", OTHER_TRUCK);
        onTrip(moving, "ACTIVE", TRUCK);
        UUID onTripWithoutTruck = load("DRAFT", OTHER_TRUCK);
        onTrip(onTripWithoutTruck, "PLANNED", null);
        UUID onTwoTrips = load("PENDING", null);
        onTrip(onTwoTrips, "PLANNED", OTHER_TRUCK);
        onTrip(onTwoTrips, "PLANNED", TRUCK);
        UUID right = load("ASSIGNED", TRUCK);
        onTrip(right, "PLANNED", TRUCK);
        UUID offTrip = load("OPEN", OTHER_TRUCK);
        UUID afterTrip = load("OPEN", null);
        onTrip(afterTrip, "CANCELLED", TRUCK);
        UUID delivered = load("DELIVERED", OTHER_TRUCK);
        onTrip(delivered, "ACTIVE", TRUCK);

        migrate();
        migrate(); // a second run finds nothing left to change

        assertLoad(waiting, "ASSIGNED", TRUCK, 2);
        assertLoad(moving, "IN_TRANSIT", TRUCK, 2);
        assertLoad(onTripWithoutTruck, "ASSIGNED", OTHER_TRUCK, 2);
        assertLoad(onTwoTrips, "ASSIGNED", TRUCK, 2);
        assertLoad(right, "ASSIGNED", TRUCK, 1);
        assertLoad(offTrip, "OPEN", OTHER_TRUCK, 1);
        assertLoad(afterTrip, "OPEN", null, 1);
        assertLoad(delivered, "DELIVERED", OTHER_TRUCK, 1);
    }

    private static void migrate() throws Exception {
        try (var sql = LoadTruckMigrationPostgresTest.class.getResourceAsStream(MIGRATION)) {
            assertThat(sql).as("tenant V71 migration resource").isNotNull();
            jdbc.execute(new String(sql.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static UUID load(String status, UUID truck) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO loads VALUES (?, ?, ?, 1)", id, status, truck);
        return id;
    }

    private static void onTrip(UUID load, String status, UUID truck) {
        UUID trip = UUID.randomUUID();
        jdbc.update("INSERT INTO trips VALUES (?, ?, ?, ?)", trip, ++trips, status, truck);
        jdbc.update("INSERT INTO trip_stops VALUES (?, ?), (?, ?)", trip, load, trip, load);
    }

    private static void assertLoad(UUID id, String status, UUID truck, long version) {
        assertThat(jdbc.queryForMap("SELECT status, assigned_truck_id, version FROM loads WHERE id = ?", id))
                .containsEntry("status", status)
                .containsEntry("assigned_truck_id", truck)
                .containsEntry("version", version);
    }
}
