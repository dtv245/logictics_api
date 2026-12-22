package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Exercises the full tenant chain on a disposable PostgreSQL 16 database. */
class V55HistoryMigrationPostgresTest {

    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("v55_history_test");

    static {
        DATABASE.start();
    }

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @Test
    void forwardMigrationBackfillsOnlyEvidenceAndProtectsHistory() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setURL(DATABASE.getJdbcUrl());
        dataSource.setUser(DATABASE.getUsername());
        dataSource.setPassword(DATABASE.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration/tenant")
                .target("54")
                .load()
                .migrate();

        UUID customerId = insertCustomer(jdbc);
        UUID employeeId = insertEmployee(jdbc, "driver");
        UUID actorId = insertEmployee(jdbc, "actor");
        UUID loadWithInvoice = insertLoad(jdbc, customerId);
        UUID loadWithEvent = insertLoad(jdbc, customerId);
        UUID loadWithExpense = insertLoad(jdbc, customerId);
        UUID tripWithStops = insertTrip(jdbc);
        UUID tripWithAssignment = insertTrip(jdbc);
        UUID tripWithEvent = insertTrip(jdbc);

        UUID arrivedStop = insertStop(
                jdbc, tripWithStops, loadWithInvoice, 1, OffsetDateTime.now().minusHours(4), null, null, null);
        UUID startedStop = insertStop(
                jdbc,
                tripWithStops,
                loadWithInvoice,
                2,
                OffsetDateTime.now().minusHours(3),
                OffsetDateTime.now().minusHours(2),
                null,
                null);
        UUID completedStop = insertStop(
                jdbc,
                tripWithStops,
                loadWithInvoice,
                3,
                OffsetDateTime.now().minusHours(3),
                OffsetDateTime.now().minusHours(2),
                OffsetDateTime.now().minusHours(1),
                null);
        UUID departedStop = insertStop(
                jdbc,
                tripWithStops,
                loadWithInvoice,
                4,
                OffsetDateTime.now().minusHours(3),
                OffsetDateTime.now().minusHours(2),
                OffsetDateTime.now().minusHours(1),
                OffsetDateTime.now());
        UUID unknownStop = insertStop(jdbc, tripWithStops, loadWithInvoice, 5, null, null, null, null);
        jdbc.update(
                "insert into trip_driver_assignments(id,trip_id,driver_id,effective_from) values (?,?,?,?)",
                UUID.randomUUID(),
                tripWithAssignment,
                employeeId,
                OffsetDateTime.now().minusDays(1));

        UUID invoiceId = UUID.randomUUID();
        jdbc.update("""
                insert into invoices(id,type,status,subtotal_amount,subtotal_currency,tax_total_amount,
                  tax_total_currency,total_amount,total_currency,load_id,customer_id,employee_id)
                values (?,'FREIGHT','DRAFT',10,'USD',0,'USD',10,'USD',?,?,?)
                """, invoiceId, loadWithInvoice, customerId, employeeId);

        UUID documentId = insertDocument(jdbc, employeeId);
        UUID eventId = UUID.randomUUID();
        jdbc.update(
                """
                insert into load_events(id,load_id,trip_id,event_type,occurred_at,actor_id,document_id)
                values (?,?,?,?,?,?,?)
                """,
                eventId,
                loadWithEvent,
                tripWithEvent,
                "STATUS_CHANGED",
                OffsetDateTime.now(),
                actorId,
                documentId);
        UUID stopEventId = UUID.randomUUID();
        jdbc.update("""
                insert into load_events(id,load_id,trip_stop_id,event_type,occurred_at)
                values (?,?,?,'STOP_EXECUTION',?)
                """, stopEventId, loadWithEvent, unknownStop, OffsetDateTime.now());
        jdbc.update("""
                insert into load_events(id,load_id,event_type,occurred_at)
                values (?,?,?,?)
                """, UUID.randomUUID(), loadWithEvent, "CREATED", OffsetDateTime.now());

        UUID orphanTripId = UUID.randomUUID();
        UUID orphanTripStopId = UUID.randomUUID();
        UUID orphanDocumentId = UUID.randomUUID();
        UUID orphanActorId = UUID.randomUUID();
        UUID legacyOrphanEventId = UUID.randomUUID();
        jdbc.update(
                """
                insert into load_events(id,load_id,trip_id,trip_stop_id,event_type,occurred_at,actor_id,document_id)
                values (?,?,?,?,?,?,?,?)
                """,
                legacyOrphanEventId,
                loadWithEvent,
                orphanTripId,
                orphanTripStopId,
                "LEGACY_REFERENCE",
                OffsetDateTime.now(),
                orphanActorId,
                orphanDocumentId);

        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration/tenant")
                .load()
                .migrate();
        assertTrue(Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration/tenant")
                .load()
                .validateWithResult()
                .validationSuccessful);

        assertEquals("ARRIVED", stopStatus(jdbc, arrivedStop));
        assertEquals("SERVICE_STARTED", stopStatus(jdbc, startedStop));
        assertEquals("SERVICE_COMPLETED", stopStatus(jdbc, completedStop));
        assertEquals("DEPARTED", stopStatus(jdbc, departedStop));
        assertEquals("PENDING", stopStatus(jdbc, unknownStop));
        assertTrue(jdbc.queryForObject("""
                select is_nullable = 'NO' from information_schema.columns
                where table_schema='public' and table_name='trip_stops' and column_name='status'
                """, Boolean.class));

        assertEquals("r", deleteAction(jdbc, "fk_loads_customers_customer_id"));
        assertEquals("r", deleteAction(jdbc, "fk_invoices_customers_customer_id"));
        assertEquals("r", deleteAction(jdbc, "fk_invoices_employees_employee_id"));
        assertEquals("r", deleteAction(jdbc, "fk_invoices_loads_load_id"));
        assertEquals("r", deleteAction(jdbc, "fk_trip_stops_trips_trip_id"));
        assertEquals("r", deleteAction(jdbc, "fk_trip_driver_assignments_trip"));
        assertEquals("r", deleteAction(jdbc, "fk_load_events_load"));
        assertEquals("r", deleteAction(jdbc, "fk_expenses_load"));
        assertEquals("r", deleteAction(jdbc, "fk_load_events_trip"));
        assertEquals("r", deleteAction(jdbc, "fk_load_events_trip_stop"));
        assertEquals("r", deleteAction(jdbc, "fk_load_events_document"));
        assertEquals("r", deleteAction(jdbc, "fk_load_events_actor"));
        assertFalse(constraintValidated(jdbc, "fk_load_events_trip"));
        assertFalse(constraintValidated(jdbc, "fk_load_events_trip_stop"));
        assertFalse(constraintValidated(jdbc, "fk_load_events_document"));
        assertFalse(constraintValidated(jdbc, "fk_load_events_actor"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from customers where id=?", customerId));
        assertEquals(1, jdbc.queryForObject("select count(*) from invoices where id=?", Integer.class, invoiceId));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from trips where id=?", tripWithStops));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from trips where id=?", tripWithAssignment));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from loads where id=?", loadWithEvent));
        assertEquals(
                4,
                jdbc.queryForObject("select count(*) from load_events where load_id=?", Integer.class, loadWithEvent));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from loads where id=?", loadWithInvoice));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from employees where id=?", employeeId));

        // Source deletion is blocked so the event keeps its attribution links.
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from documents where id=?", documentId));
        assertThrows(
                DataIntegrityViolationException.class, () -> jdbc.update("delete from employees where id=?", actorId));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from trips where id=?", tripWithEvent));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from trip_stops where id=?", unknownStop));
        Map<String, Object> event = jdbc.queryForMap(
                "select trip_id,trip_stop_id,document_id,actor_id from load_events where id=?", eventId);
        assertEquals(tripWithEvent, event.get("trip_id"));
        assertEquals(null, event.get("trip_stop_id"));
        assertEquals(documentId, event.get("document_id"));
        assertEquals(actorId, event.get("actor_id"));
        assertEquals(1, jdbc.queryForObject("select count(*) from load_events where id=?", Integer.class, eventId));
        assertEquals(
                unknownStop,
                jdbc.queryForObject("select trip_stop_id from load_events where id=?", UUID.class, stopEventId));

        Map<String, Object> orphanEvent = jdbc.queryForMap(
                "select trip_id,trip_stop_id,document_id,actor_id from load_events where id=?", legacyOrphanEventId);
        assertEquals(orphanTripId, orphanEvent.get("trip_id"));
        assertEquals(orphanTripStopId, orphanEvent.get("trip_stop_id"));
        assertEquals(orphanDocumentId, orphanEvent.get("document_id"));
        assertEquals(orphanActorId, orphanEvent.get("actor_id"));

        UUID unreferencedEmployeeId = insertEmployee(jdbc, "unreferenced");
        UUID unreferencedDocumentId = insertDocument(jdbc, unreferencedEmployeeId);
        UUID unreferencedTripId = insertTrip(jdbc);
        UUID unreferencedStopId = insertStop(jdbc, unreferencedTripId, loadWithEvent, 1, null, null, null, null);
        assertEquals(1, jdbc.update("delete from documents where id=?", unreferencedDocumentId));
        assertEquals(1, jdbc.update("delete from employees where id=?", unreferencedEmployeeId));
        assertEquals(1, jdbc.update("delete from trip_stops where id=?", unreferencedStopId));
        assertEquals(1, jdbc.update("delete from trips where id=?", unreferencedTripId));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into load_events(id,load_id,trip_id,event_type,occurred_at)
                values (?,?,?,'INVALID_NEW_TRIP',?)
                """, UUID.randomUUID(), loadWithEvent, UUID.randomUUID(), OffsetDateTime.now()));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into load_events(id,load_id,trip_stop_id,event_type,occurred_at)
                values (?,?,?,'INVALID_NEW_STOP',?)
                """, UUID.randomUUID(), loadWithEvent, UUID.randomUUID(), OffsetDateTime.now()));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into load_events(id,load_id,document_id,event_type,occurred_at)
                values (?,?,?,'INVALID_NEW_DOCUMENT',?)
                """, UUID.randomUUID(), loadWithEvent, UUID.randomUUID(), OffsetDateTime.now()));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into load_events(id,load_id,actor_id,event_type,occurred_at)
                values (?,?,?,'INVALID_NEW_ACTOR',?)
                """, UUID.randomUUID(), loadWithEvent, UUID.randomUUID(), OffsetDateTime.now()));

        UUID expenseId = UUID.randomUUID();
        jdbc.update("""
                insert into expenses(id,type,status,expense_date,amount_amount,amount_currency,load_id)
                values (?,'OTHER','APPROVED',current_timestamp,25,'USD',?)
                """, expenseId, loadWithExpense);
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("delete from loads where id=?", loadWithExpense));
        assertEquals(
                loadWithExpense, jdbc.queryForObject("select load_id from expenses where id=?", UUID.class, expenseId));

        UUID sourceId = UUID.randomUUID();
        jdbc.update("""
                insert into shipment_costs(id,load_id,category,cost_basis,status,source_type,source_id,amount,currency)
                values (?,?,'OTHER','ACTUAL','DRAFT','MANUAL',?,10,'USD')
                """, UUID.randomUUID(), loadWithExpense, sourceId);
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into shipment_costs(id,load_id,category,cost_basis,status,source_type,source_id,amount,currency)
                values (?,?,'OTHER','ACTUAL','DRAFT','MANUAL',?,10,'USD')
                """, UUID.randomUUID(), loadWithExpense, sourceId));

        UUID periodId = UUID.randomUUID();
        jdbc.update(
                "insert into pay_periods(id,period_code,start_date,end_date) values (?,?,current_date,current_date)",
                periodId,
                "period-" + periodId);
        UUID runId = UUID.randomUUID();
        jdbc.update(
                "insert into payroll_runs(id,run_number,pay_period_id,currency,status) values (?,?,?,'USD','DRAFT')",
                runId,
                "run-" + runId,
                periodId);
        UUID itemId = UUID.randomUUID();
        jdbc.update("""
                insert into payroll_run_items(id,payroll_run_id,driver_id,currency,gross_amount,
                  other_deduction_amount,reimbursement_amount,status)
                values (?,?,?,'USD',100,0,0,'CALCULATED')
                """, itemId, runId, employeeId);
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into payroll_payments(id,payroll_run_item_id,idempotency_key,payment_method,status,amount,currency)
                values (?,?,?,'CHEQUE','SCHEDULED',100,'USD')
                """, UUID.randomUUID(), itemId, "bad-method-" + UUID.randomUUID()));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                insert into payroll_payments(id,payroll_run_item_id,idempotency_key,payment_method,status,amount,currency)
                values (?,?,?,'BANK_TRANSFER','SCHEDULED',-1,'USD')
                """, UUID.randomUUID(), itemId, "bad-amount-" + UUID.randomUUID()));
        jdbc.update("""
                insert into payroll_payments(id,payroll_run_item_id,idempotency_key,payment_method,status,amount,currency)
                values (?,?,?,'MANUAL','SCHEDULED',100,'USD')
                """, UUID.randomUUID(), itemId, "valid-method-" + UUID.randomUUID());

        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from information_schema.columns where table_schema='public'
                  and table_name='customers' and column_name='created_at')
                """, Boolean.class));
        assertFalse(jdbc.queryForObject("""
                select exists(select 1 from information_schema.columns where table_schema='public'
                  and table_name='customers' and column_name='CreatedAt')
                """, Boolean.class));
    }

    @Test
    void failedV56MigrationRollsBackEarlierConstraintReplacement() {
        String rollbackDatabase = "v56_rollback_test";
        JdbcTemplate adminJdbc = new JdbcTemplate(dataSourceFor("postgres"));
        adminJdbc.execute("create database " + rollbackDatabase);

        PGSimpleDataSource rollbackDataSource = dataSourceFor(rollbackDatabase);
        JdbcTemplate jdbc = new JdbcTemplate(rollbackDataSource);
        Flyway flyway = Flyway.configure()
                .dataSource(rollbackDataSource)
                .locations("classpath:db/migration/tenant")
                .target("55")
                .load();
        flyway.migrate();

        // Force V56 to fail after it has already replaced the trip FK.
        jdbc.execute("alter table public.load_events drop constraint fk_load_events_trip_stop");

        assertThrows(
                FlywayException.class,
                () -> Flyway.configure()
                        .dataSource(rollbackDataSource)
                        .locations("classpath:db/migration/tenant")
                        .load()
                        .migrate());

        // PostgreSQL transaction rollback restores the V55 action and leaves V56 unapplied.
        assertEquals("n", deleteAction(jdbc, "fk_load_events_trip"));
        assertEquals("55", flyway.info().current().getVersion().getVersion());
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from flyway_schema_history where version='56'
                """, Integer.class));
    }

    private static UUID insertCustomer(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into customers(id,name,status,is_vat_exempt) values (?,?,'ACTIVE',false)",
                id,
                "Customer " + id);
        return id;
    }

    private static UUID insertEmployee(JdbcTemplate jdbc, String suffix) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)
                values (?,?,?,'Fixture','HOURLY','ACTIVE',current_timestamp,0,'USD')
                """, id, suffix + "-" + id + "@test.invalid", suffix);
        return id;
    }

    private static UUID insertLoad(JdbcTemplate jdbc, UUID customerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into loads(id,name,type,status,distance,is_in_proximity,customer_id,source,is_hazmat,
                  delivery_cost_amount,delivery_cost_currency,destination_address_city,destination_address_country,
                  destination_address_line1,destination_address_state,destination_address_zip_code,
                  destination_location_latitude,destination_location_longitude,origin_address_city,origin_address_country,
                  origin_address_line1,origin_address_state,origin_address_zip_code,origin_location_latitude,origin_location_longitude)
                values (?,?,'GENERAL','OPEN',0,false,?,'API',false,0,'USD','City','US','1 Main','CA','90001',0,0,
                  'City','US','1 Main','CA','90001',0,0)
                """, id, "Load " + id, customerId);
        return id;
    }

    private static UUID insertTrip(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into trips(id,name,total_distance,status) values (?,? ,0,'PLANNED')", id, "Trip " + id);
        return id;
    }

    private static UUID insertStop(
            JdbcTemplate jdbc,
            UUID tripId,
            UUID loadId,
            int order,
            OffsetDateTime arrived,
            OffsetDateTime started,
            OffsetDateTime completed,
            OffsetDateTime departed) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into trip_stops(id,type,trip_id,"order",arrived_at,load_id,address_city,address_country,
                  address_line1,address_state,address_zip_code,location_latitude,location_longitude,
                  service_started_at,service_completed_at,departed_at)
                values (?,'PICKUP',?,?,?,?, 'City','US','1 Main','CA','90001',0,0,?,?,?)
                """, id, tripId, order, arrived, loadId, started, completed, departed);
        return id;
    }

    private static UUID insertDocument(JdbcTemplate jdbc, UUID uploadedBy) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into documents(id,owner_type,file_name,original_file_name,content_type,file_size_bytes,
                  blob_path,blob_container,type,uploaded_by_id)
                values (?,'TENANT','file.pdf','file.pdf','application/pdf',1,'fixture/file.pdf','fixture','OTHER',?)
                """, id, uploadedBy);
        return id;
    }

    private static String stopStatus(JdbcTemplate jdbc, UUID stopId) {
        return jdbc.queryForObject("select status from trip_stops where id=?", String.class, stopId);
    }

    private static String deleteAction(JdbcTemplate jdbc, String name) {
        return jdbc.queryForObject("select confdeltype::text from pg_constraint where conname=?", String.class, name);
    }

    private static boolean constraintValidated(JdbcTemplate jdbc, String name) {
        return jdbc.queryForObject("select convalidated from pg_constraint where conname=?", Boolean.class, name);
    }

    private static PGSimpleDataSource dataSourceFor(String databaseName) {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setURL(DATABASE.getJdbcUrl().replace("/v55_history_test", "/" + databaseName));
        dataSource.setUser(DATABASE.getUsername());
        dataSource.setPassword(DATABASE.getPassword());
        return dataSource;
    }
}
