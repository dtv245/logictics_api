package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.company.logicstic.dto.customer.CreateCustomerRequest;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadItemRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.service.customer.CustomerService;
import com.company.logicstic.service.load.LoadItemService;
import com.company.logicstic.service.load.LoadService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false"
        })
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*codex_.*")
class LoadItemsAndCustomerContactPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", () -> System.getenv("TASK_DB_URL"));
        p.add("spring.datasource.username", () -> System.getenv("TASK_DB_USER"));
        p.add("spring.datasource.password", () -> System.getenv("TASK_DB_PASSWORD"));
    }

    @Autowired
    CustomerService customers;

    @Autowired
    LoadService loads;

    @Autowired
    LoadItemService loadItems;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate() {
        String email = UUID.randomUUID() + "@items-fixture.invalid";
        jdbc.update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)
                values (?,?,'Items','Fixture','HOURLY','ACTIVE',now(),0,'USD')
                """, UUID.randomUUID(), email);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        email, "fixture", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    private static CreateCustomerRequest customer(String name, String code, String contact, String contactPhone) {
        return new CreateCustomerRequest(
                name,
                null,
                null,
                "ACTIVE",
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
                code,
                contact,
                contactPhone);
    }

    private UUID load(Double weightLbs, Double volumeCuft) {
        UUID customer = UUID.randomUUID();
        jdbc.update(
                "insert into customers(id,name,status,is_vat_exempt) values (?,'Items customer','ACTIVE',false)",
                customer);
        return loads.create(new CreateLoadRequest(
                        "Items fixture",
                        "FTL",
                        "OPEN",
                        10.0,
                        false,
                        customer,
                        null,
                        null,
                        "MANUAL",
                        null,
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
                        "VND",
                        "Origin",
                        null,
                        "HCM",
                        "HCM",
                        "70000",
                        "VN",
                        10.77,
                        106.70,
                        "Destination",
                        null,
                        "HN",
                        "HN",
                        "10000",
                        "VN",
                        21.02,
                        105.85,
                        null,
                        null,
                        weightLbs,
                        volumeCuft))
                .id();
    }

    @Test
    void customerCodeIsNormalisedUniqueAndContactIsStored() {
        authenticate();
        String code = "mp-" + UUID.randomUUID().toString().substring(0, 8);
        var created = customers.create(customer("Minh Phát", "  " + code + " ", " Nguyễn Văn A ", "0901 234 567"));
        assertEquals(code.toUpperCase(), created.code());
        assertEquals("Nguyễn Văn A", created.contactName());
        assertEquals("0901 234 567", created.contactPhone());

        var duplicate =
                assertThrows(ConflictException.class, () -> customers.create(customer("Khác", code, null, null)));
        assertEquals("CUSTOMER_CODE_TAKEN", duplicate.getCode());

        // Updating the same customer with its own code is allowed; blank clears contact fields.
        var updated = customers.update(created.id(), customer("Minh Phát", code.toUpperCase(), " ", null));
        assertEquals(code.toUpperCase(), updated.code());
        assertNull(updated.contactName());
        assertEquals(
                1,
                customers.search(code, null, 1, 20, "createdAt", true).items().size());
    }

    @Test
    void databaseRejectsMalformedOrDuplicateCodes() {
        String code = "DUP" + System.nanoTime() % 100000;
        jdbc.update(
                "insert into customers(id,name,status,is_vat_exempt,code) values (?,'A','ACTIVE',false,?)",
                UUID.randomUUID(),
                code);
        assertThrows(
                DataAccessException.class,
                () -> jdbc.update(
                        "insert into customers(id,name,status,is_vat_exempt,code) values (?,'B','ACTIVE',false,?)",
                        UUID.randomUUID(),
                        code));
        assertThrows(
                DataAccessException.class,
                () -> jdbc.update(
                        "insert into customers(id,name,status,is_vat_exempt,code) values (?,'C','ACTIVE',false,'lower case')",
                        UUID.randomUUID()));
    }

    @Test
    void cargoLinesAreReplacedValidatedAndRemovedWithTheLoad() {
        authenticate();
        UUID loadId = load(1000.0, 100.0);
        var first = loadItems.replace(
                loadId,
                List.of(
                        new LoadItemRequest("Nước giải khát", "SKU-1", 20, "pallet", 600.0, 60.0),
                        new LoadItemRequest("Bánh kẹo", null, 40, "CARTON", 400.0, 40.0)));
        assertEquals(2, first.items().size());

        var second =
                loadItems.replace(loadId, List.of(new LoadItemRequest("Hàng tổng hợp", null, 1, "OTHER", null, null)));
        assertEquals(1, second.items().size());
        assertEquals(1, second.items().get(0).lineNo());
        assertEquals(1, jdbc.queryForObject("select count(*) from load_items where load_id=?", Integer.class, loadId));

        var mismatch = assertThrows(
                ApiException.class,
                () -> loadItems.replace(
                        loadId, List.of(new LoadItemRequest("Quá tải", null, 1, "PALLET", 2000.0, null))));
        assertEquals("LOAD_ITEMS_WEIGHT_MISMATCH", mismatch.getCode());
        assertEquals(1, loadItems.get(loadId).items().size(), "a rejected replace keeps the previous lines");

        assertThrows(DataAccessException.class, () -> jdbc.update("""
                insert into load_items(id,load_id,line_no,description,quantity,unit) values (?,?,9,'x',0,'PALLET')
                """, UUID.randomUUID(), loadId));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
                insert into load_items(id,load_id,line_no,description,quantity,unit) values (?,?,9,'x',1,'TON')
                """, UUID.randomUUID(), loadId));

        jdbc.update("delete from load_items where load_id=?", loadId);
        jdbc.update(
                "insert into load_items(id,load_id,line_no,description,quantity,unit) values (?,?,1,'x',1,'BAG')",
                UUID.randomUUID(),
                loadId);
        jdbc.update("delete from loads where id=?", loadId);
        assertEquals(0, jdbc.queryForObject("select count(*) from load_items where load_id=?", Integer.class, loadId));
    }
}
