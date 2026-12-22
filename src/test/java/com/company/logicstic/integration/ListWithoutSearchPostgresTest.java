package com.company.logicstic.integration;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.integration.lark.auth.InternalTokenService;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantRoutingDataSource;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Regression: list endpoints called without {@code search} bound a null parameter inside
 * {@code LOWER(CONCAT(...))}, which PostgreSQL typed as bytea ("function lower(bytea) does
 * not exist") and the API answered 500.
 */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=false",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false"
        })
@Import(CurrentUserApiPostgresTest.Tenants.class)
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*codex_.*")
class ListWithoutSearchPostgresTest {
    @Autowired
    WebApplicationContext web;

    @Autowired
    TenantRoutingDataSource routing;

    @Autowired
    InternalTokenService tokens;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
    }

    private JdbcTemplate db() {
        return new JdbcTemplate(routing.getRegisteredDataSource("identity-a").orElseThrow());
    }

    private String bearer() {
        return "Bearer "
                + tokens.createInternalToken(
                        "list-reader", "list-reader@c.test", "identity-a", List.of("ADMIN"), "List reader", null);
    }

    @Test
    void trucksListWithAndWithoutSearch() throws Exception {
        String number = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        db().update(
                        "insert into trucks(id,number,type,vehicle_capacity,status,is_hazmat_placarded,adr_equipment_allowed_classes,adr_equipment_is_adr_certified,version) values (?,?,'SEMI_TRUCK',20000,'available',false,'',false,0)",
                        UUID.randomUUID(),
                        number);
        mvc().perform(get("/api/trucks")
                        .header("Authorization", bearer())
                        .param("page", "1")
                        .param("pageSize", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mvc().perform(get("/api/trucks").header("Authorization", bearer()).param("search", number.toLowerCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].number").value(number));
    }

    @Test
    void enumVocabularyIsPublishedAndWritesStoreCanonicalValues() throws Exception {
        mvc().perform(get("/api/meta/enums").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data['trucks.status'][1]").value("IN_USE"))
                .andExpect(jsonPath("$.data['invoices.taxBehavior'][0]").value("EXCLUSIVE"));

        String number = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String body = """
                {"number":"%s","type":"semi_truck","vehicleCapacity":20000,"status":"in use","isHazmatPlacarded":false}
                """.formatted(number);
        mvc().perform(post("/api/trucks")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("IN_USE"))
                .andExpect(jsonPath("$.data.type").value("SEMI_TRUCK"));
        mvc().perform(get("/api/trucks")
                        .header("Authorization", bearer())
                        .param("status", "in_use")
                        .param("search", number))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1));

        mvc().perform(post("/api/trucks")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("in use", "parked").replace(number, number + "X")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENUM_VALUE_INVALID"))
                .andExpect(jsonPath("$.errors[0].field").value("status"));
        mvc().perform(get("/api/trucks").header("Authorization", bearer()).param("status", "parked"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));
    }

    @Test
    void employeesListWithAndWithoutSearch() throws Exception {
        String email = "list-" + UUID.randomUUID() + "@c.test";
        db().update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)
                values (?,?,'Listing','Fixture','HOURLY','ACTIVE',now(),0,'USD')""", UUID.randomUUID(), email);
        mvc().perform(get("/api/employees")
                        .header("Authorization", bearer())
                        .param("page", "1")
                        .param("pageSize", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mvc().perform(get("/api/employees").header("Authorization", bearer()).param("search", email.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1));
    }
}
