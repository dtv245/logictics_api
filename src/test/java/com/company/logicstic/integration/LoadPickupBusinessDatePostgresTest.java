package com.company.logicstic.integration;

import static com.company.logicstic.integration.TestIdentity.signIn;
import static com.company.logicstic.integration.TestIdentity.signOut;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.dto.load.PickupBusinessDateProvenance;
import com.company.logicstic.dto.load.SetPickupBusinessDateRequest;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.service.load.LoadService;
import com.company.logicstic.service.rating.LoadPickupBusinessDateService;
import com.company.logicstic.service.rating.LoadRatingContextService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false"
        })
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*codex_.*")
class LoadPickupBusinessDatePostgresTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", () -> System.getenv("TASK_DB_URL"));
        p.add("spring.datasource.username", () -> System.getenv("TASK_DB_USER"));
        p.add("spring.datasource.password", () -> System.getenv("TASK_DB_PASSWORD"));
    }

    @Autowired
    LoadService loads;

    @Autowired
    LoadPickupBusinessDateService dates;

    @Autowired
    LoadRatingContextService rating;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper json;

    private record Fixture(UUID customer, UUID actor, String email) {}

    private Fixture fixture() {
        UUID customer = UUID.randomUUID(), actor = UUID.randomUUID();
        String email = actor + "@pickup-fixture.invalid";
        jdbc.update(
                "insert into customers(id,name,status,is_vat_exempt) values (?,'Pickup fixture','ACTIVE',false)",
                customer);
        jdbc.update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)
                values (?,?,'Pickup','Fixture','HOURLY','ACTIVE',now(),0,'USD')
                """, actor, email);
        signIn(email, "ACCOUNTANT");
        return new Fixture(customer, actor, email);
    }

    @AfterEach
    void clearAuthentication() {
        signOut();
    }

    private PickupBusinessDateProvenance provenance() {
        return new PickupBusinessDateProvenance(
                "CUSTOMER_CONFIRMED_PICKUP", "Verified promised pickup date", "fixture agreement reference");
    }

    private CreateLoadRequest request(UUID customer, String timestamp, LocalDate date) {
        return new CreateLoadRequest(
                "Date fixture",
                "FTL",
                "DRAFT",
                1.0,
                false,
                customer,
                null,
                null,
                "MANUAL",
                timestamp == null ? null : OffsetDateTime.parse(timestamp),
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                BigDecimal.ZERO,
                "USD",
                "Origin",
                null,
                "City",
                "TX",
                "00000",
                "US",
                41.0,
                -87.0,
                "Destination",
                null,
                "City",
                "TX",
                "00000",
                "US",
                32.0,
                -96.0,
                date,
                date == null ? null : provenance(),
                null,
                null);
    }

    @Test
    void createCapturesExactLocalDateIndependentlyOfAppointmentOffsetAndAuditsActor() {
        var f = fixture();
        var expected = LocalDate.of(2026, 2, 1);
        var load = loads.create(request(f.customer(), "2026-02-01T00:30:00+14:00", expected));
        assertEquals(expected, load.requestedPickupBusinessDate());
        assertEquals(
                expected,
                jdbc.queryForObject(
                        "select requested_pickup_business_date from loads where id=?", LocalDate.class, load.id()));
        assertEquals(
                f.actor(),
                jdbc.queryForObject(
                        "select actor_id from load_pickup_business_date_changes where id=?",
                        UUID.class,
                        load.pickupBusinessDateChangeId()));
        assertEquals(
                "CUSTOMER_CONFIRMED_PICKUP",
                jdbc.queryForObject(
                        "select reason_code from load_pickup_business_date_changes where id=?",
                        String.class,
                        load.pickupBusinessDateChangeId()));
        assertEquals(expected, rating.pricingDate(load.id()).pricingDate());
        assertEquals("LOAD_REQUESTED_PICKUP_DATE", rating.pricingDate(load.id()).pricingDateSource());
    }

    @Test
    void updateExplicitLocalDateHasItsOwnChainedAuditAndKeepsCapturedInput() {
        var f = fixture();
        var first = loads.create(request(f.customer(), "2026-01-01T00:00:00Z", LocalDate.of(2026, 1, 1)));
        var capturedInput = rating.pricingDate(first.id());
        var next = loads.update(
                first.id(),
                UpdateLoadRequest.from(
                        request(f.customer(), "2026-01-01T00:00:00Z", LocalDate.of(2026, 1, 2)), first.version()));
        assertEquals(LocalDate.of(2026, 1, 2), next.requestedPickupBusinessDate());
        assertNotEquals(first.pickupBusinessDateChangeId(), next.pickupBusinessDateChangeId());
        assertEquals(
                first.pickupBusinessDateChangeId(),
                jdbc.queryForObject(
                        "select previous_change_id from load_pickup_business_date_changes where id=?",
                        UUID.class,
                        next.pickupBusinessDateChangeId()));
        assertEquals(
                LocalDate.of(2026, 1, 1),
                capturedInput.pricingDate()); // immutable input, not a fake accepted financial snapshot
        assertEquals(first.pickupBusinessDateChangeId(), capturedInput.sourceChangeId());
    }

    @Test
    void sendingBackTheLoadAsReadLosesNothingAndNeedsNoDateReason() {
        var f = fixture();
        var id = loads.create(request(f.customer(), "2026-01-01T00:00:00Z", LocalDate.of(2026, 1, 1)))
                .id();
        jdbc.update("""
                update loads set external_source_provider='DAT', external_source_id='D-1',
                external_broker_reference='BR-9' where id=?
                """, id);
        String before = storedLoad(id);

        loads.update(id, sentBack(loads.getById(id), Map.of()));
        assertEquals(before, storedLoad(id));

        var moved = sentBack(loads.getById(id), Map.of("requestedPickupBusinessDate", "2026-01-02"));
        assertEquals(
                "LOAD_PICKUP_DATE_PROVENANCE_REQUIRED",
                assertThrows(BadRequestException.class, () -> loads.update(id, moved))
                        .getCode());
    }

    private String storedLoad(UUID id) {
        return jdbc.queryForObject(
                "select (to_jsonb(l) - 'version' - 'last_modified_at' - 'last_modified_by')::text from loads l where id=?",
                String.class,
                id);
    }

    /** What an edit form sends: every field of the update request that the load view returned. */
    private UpdateLoadRequest sentBack(LoadView read, Map<String, Object> edits) {
        Map<String, Object> view = json.convertValue(read, new TypeReference<>() {});
        Map<String, Object> body = new HashMap<>();
        for (var field : UpdateLoadRequest.class.getRecordComponents()) {
            body.put(field.getName(), view.get(field.getName()));
        }
        body.put("expectedVersion", read.version());
        body.putAll(edits);
        return json.convertValue(body, UpdateLoadRequest.class);
    }

    @Test
    void appointmentEditDoesNotRecomputeOrClearPromisedDate() {
        var f = fixture();
        var first = loads.create(request(f.customer(), "2026-01-01T12:00:00Z", LocalDate.of(2026, 1, 1)));
        var next = loads.update(
                first.id(),
                UpdateLoadRequest.from(request(f.customer(), "2027-12-31T23:45:00-12:00", null), first.version()));
        assertEquals(first.requestedPickupBusinessDate(), next.requestedPickupBusinessDate());
        assertEquals(first.pickupBusinessDateChangeId(), next.pickupBusinessDateChangeId());
        assertEquals(
                1,
                jdbc.queryForObject(
                        "select count(*) from load_pickup_business_date_changes where load_id=?",
                        Integer.class,
                        first.id()));
    }

    @Test
    void legacyTimestampOnlyLoadStaysNullAndRatingRejectsWithoutAnyFallback() {
        var f = fixture();
        var load = loads.create(request(f.customer(), "2026-02-01T23:45:00-12:00", null));
        assertNull(load.requestedPickupBusinessDate());
        assertEquals(
                "RATING_PRICING_DATE_REQUIRED",
                assertThrows(BadRequestException.class, () -> rating.pricingDate(load.id()))
                        .getCode());
        jdbc.update("update loads set requested_pickup_date='2030-01-01T00:00:00Z' where id=?", load.id());
        assertNull(loads.getById(load.id()).requestedPickupBusinessDate());
        assertEquals(
                0,
                jdbc.queryForObject(
                        "select count(*) from load_pickup_business_date_changes where load_id=?",
                        Integer.class,
                        load.id()));
    }

    @Test
    void explicitHistoricalRemediationIsAuditedAndRejectsStaleCorrections() {
        var f = fixture();
        var load = loads.create(request(f.customer(), "2026-01-01T00:00:00Z", null));
        var corrected = dates.remediate(
                load.id(), new SetPickupBusinessDateRequest(LocalDate.of(2026, 1, 2), provenance(), null));
        assertEquals(LocalDate.of(2026, 1, 2), corrected.requestedPickupBusinessDate());
        assertEquals(
                "LOAD_PICKUP_DATE_CONFLICT",
                assertThrows(
                                ApiException.class,
                                () -> dates.remediate(
                                        load.id(),
                                        new SetPickupBusinessDateRequest(LocalDate.of(2026, 1, 3), provenance(), null)))
                        .getCode());
        assertEquals(
                "LOAD_PICKUP_DATE_PROVENANCE_REQUIRED",
                assertThrows(
                                BadRequestException.class,
                                () -> dates.remediate(
                                        load.id(),
                                        new SetPickupBusinessDateRequest(
                                                LocalDate.of(2026, 1, 3),
                                                null,
                                                corrected.pickupBusinessDateChangeId())))
                        .getCode());
    }

    @Test
    void databaseBlocksUnauditedDateRewriteAndAuditMutation() {
        var f = fixture();
        var load = loads.create(request(f.customer(), null, LocalDate.of(2026, 1, 1)));
        assertThrows(
                DataAccessException.class,
                () -> jdbc.update(
                        "update loads set requested_pickup_business_date='2026-02-01' where id=?", load.id()));
        assertThrows(
                DataAccessException.class,
                () -> jdbc.update(
                        "update load_pickup_business_date_changes set reason='rewritten' where id=?",
                        load.pickupBusinessDateChangeId()));
        assertThrows(
                DataAccessException.class,
                () -> jdbc.update(
                        "delete from load_pickup_business_date_changes where id=?", load.pickupBusinessDateChangeId()));
    }

    @Test
    void unauthorizedDateInputRollsBackCreateAndCannotFabricateAudit() {
        var f = fixture();
        signIn(f.email(), "DRIVER");
        assertThrows(
                ForbiddenException.class, () -> loads.create(request(f.customer(), null, LocalDate.of(2026, 1, 1))));
        assertEquals(
                0, jdbc.queryForObject("select count(*) from loads where customer_id=?", Integer.class, f.customer()));
    }
}
