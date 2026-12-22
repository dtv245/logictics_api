package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.integration.lark.auth.LarkAuthClient;
import com.company.logicstic.integration.lark.auth.LarkAuthService;
import com.company.logicstic.integration.lark.auth.LarkTokenResponse;
import com.company.logicstic.integration.lark.auth.LarkUserResponse;
import com.company.logicstic.integration.lark.auth.OAuthStateService;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LarkUserMappingRepository;
import com.company.logicstic.tenancy.TenantContext;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.flywaydb.core.Flyway;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** Real callback, PostgreSQL constraints and concurrent first-login transactions. */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false",
            "app.lark.default-tenant-id=lark-mapping-test",
            "spring.flyway.enabled=true",
            "spring.jpa.hibernate.ddl-auto=validate"
        })
class LarkEmployeeMappingPostgresTest {
    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("lark_mapping_test");

    static {
        DATABASE.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @Autowired
    WebApplicationContext web;

    @Autowired
    LarkAuthService login;

    @Autowired
    OAuthStateService states;

    @Autowired
    LarkUserMappingRepository mappings;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Flyway flyway;

    @Autowired
    PlatformTransactionManager transactions;

    @MockitoBean
    LarkAuthClient provider;

    @MockitoSpyBean
    EmployeeRepository employees;

    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
    }

    private String id() {
        return UUID.randomUUID().toString();
    }

    private UUID employee(String email, String status) {
        UUID employee = UUID.randomUUID(), role = UUID.randomUUID();
        jdbc.update("insert into tenant_roles(id,name,normalized_name) values (?,'DISPATCHER','DISPATCHER')", role);
        jdbc.update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,
                    salary_amount,salary_currency,employee_type,role_id)
                values (?,?,'Lark','Fixture','HOURLY',?,now(),0,'USD','OFFICE_STAFF',?)
                """, employee, email, status, role);
        return employee;
    }

    private void profile(String open, String union, String email, String enterpriseEmail) {
        var token = new LarkTokenResponse(0, "success", null);
        when(provider.exchangeCodeForToken(anyString(), anyString())).thenReturn(token);
        when(provider.extractUser(token))
                .thenReturn(new LarkUserResponse(
                        open, union, "lark-user-id", email, enterpriseEmail, "Lark Fixture", null, null, null));
    }

    private ResultActions callback() throws Exception {
        return mvc().perform(post("/api/auth/lark/callback")
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("code", "fixture-code", "state", states.createState("/")))));
    }

    private void mapping(UUID employee, String open, String union, String email) {
        jdbc.update("""
                insert into lark_user_mappings(id,employee_id,open_id,union_id,email,updated_at)
                values (?,?,?,?,?,now())
                """, UUID.randomUUID(), employee, open, union, email);
    }

    @Test
    void precreatedEmailMappingReceivesIdentifiersAndTokenWorksThroughFilter() throws Exception {
        String email = id() + "@company.test", open = id(), union = id();
        UUID employee = employee("  " + email.toUpperCase(Locale.ROOT) + "  ", "ACTIVE");
        mapping(employee, null, null, email);
        profile(" " + open + " ", " " + union + " ", " " + email.toUpperCase(Locale.ROOT) + " ", null);
        var response = callback()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeId").value(employee.toString()))
                .andExpect(jsonPath("$.data.roles[0]").value("DISPATCHER"))
                .andReturn()
                .getResponse();
        var row = jdbc.queryForMap("select * from lark_user_mappings where open_id=?", open);
        assertEquals(employee, row.get("employee_id"));
        assertEquals(email, row.get("email"));
        assertEquals(union, row.get("union_id"));
        assertEquals("lark-user-id", row.get("lark_user_id"));
        assertNotNull(row.get("created_at"));
        assertNotNull(row.get("updated_at"));
        String bearer = json.readTree(response.getContentAsString())
                .get("data")
                .get("accessToken")
                .asText();
        mvc().perform(get("/api/me").header("Authorization", "Bearer " + bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subject").value(open));
        verify(employees, never()).save(any());
    }

    @Test
    void existingOpenMappingWinsOverDifferentUnionMappingAndDifferentEmail() throws Exception {
        String open = id(), union = id(), email = id() + "@company.test";
        UUID linked = employee(id() + "@company.test", "ACTIVE"), other = employee(email, "ACTIVE");
        mapping(linked, open, null, "old@company.test");
        mapping(other, null, union, email);
        profile(open, union, email, null);
        callback()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeId").value(linked.toString()));
        verify(employees, never()).save(any());
    }

    @Test
    void unionMappingWorksWithNewOpenIdAndWithoutEmail() throws Exception {
        String union = id();
        UUID linked = employee(id() + "@company.test", "ACTIVE");
        mapping(linked, null, union, "old@company.test");
        profile(id(), union, null, null);
        callback()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeId").value(linked.toString()));
    }

    @Test
    void missingEmployeeIsHttp403WithoutMapping() throws Exception {
        String open = id();
        profile(open, null, id() + "@missing.test", null);
        forbiddenWithoutMapping(open);
    }

    @Test
    void matchingEmployeeEmailWithoutMappingIsHttp403() throws Exception {
        String email = id() + "@company.test", open = id();
        employee(email, "ACTIVE");
        profile(open, null, email, null);
        forbiddenWithoutMapping(open);
        assertEquals(
                0, jdbc.queryForObject("select count(*) from lark_user_mappings where email=?", Integer.class, email));
    }

    @Test
    void mappedDriverIsHttp403WithDriverSpecificCode() throws Exception {
        String email = id() + "@company.test", open = id();
        UUID driver = employee(email, "ACTIVE");
        jdbc.update("update employees set employee_type='DRIVER' where id=?", driver);
        mapping(driver, open, null, email);
        profile(open, null, email, null);
        callback()
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DRIVER_LOGIN_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message")
                        .value(Matchers.containsString("Driver records cannot sign in through Lark")));
    }

    @Test
    void duplicateNormalizedEmailsIncludingInactiveEmployeeAreHttp403() throws Exception {
        String email = id() + "@company.test", open = id();
        employee(email, "ACTIVE");
        employee(" " + email.toUpperCase(Locale.ROOT) + " ", "INACTIVE");
        profile(open, null, email, null);
        forbiddenWithoutMapping(open);
    }

    @Test
    void inactiveEmployeeAndInactiveExistingMappingAreHttp403() throws Exception {
        String email = id() + "@company.test", open = id();
        UUID inactive = employee(email, "INACTIVE");
        profile(open, null, email, null);
        forbiddenWithoutMapping(open);
        mapping(inactive, open, null, email);
        profile(open, null, id() + "@different.test", null);
        callback()
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("LARK_EMPLOYEE_NOT_LINKED"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n"})
    void absentEmailIsHttp403(String email) throws Exception {
        String open = id();
        profile(open, null, email, null);
        forbiddenWithoutMapping(open);
    }

    @Test
    void enterpriseEmailCanBindPrecreatedMappingWhenPersonalEmailIsBlank() throws Exception {
        String email = id() + "@company.test", open = id();
        UUID employee = employee(email, "ACTIVE");
        mapping(employee, null, null, email);
        profile(open, null, " ", " " + email.toUpperCase(Locale.ROOT) + " ");
        callback()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeId").value(employee.toString()));
        assertEquals(
                email, jdbc.queryForObject("select email from lark_user_mappings where open_id=?", String.class, open));
    }

    @ParameterizedTest
    @ValueSource(strings = {"open_id", "union_id"})
    void concurrentFirstLoginsPersistOneMappingAndOuterTransactionsStillCommit(String identity) throws Exception {
        String openId = id(), unionId = id(), email = id() + "@company.test";
        String stable = identity.equals("open_id") ? openId : unionId;
        UUID employee = employee(email, "ACTIVE");
        mapping(employee, null, identity.equals("union_id") ? unionId : null, email);
        profile(openId, unionId, email, null);
        String firstState = states.createState("/");
        String secondState = states.createState("/");
        try (var pool = Executors.newFixedThreadPool(2)) {
            Function<String, Callable<UUID>> work = state -> () -> {
                try {
                    return new TransactionTemplate(transactions).execute(status -> {
                        UUID resolved = login.handleCallback("code", state, null, null, null)
                                .employeeId();
                        assertEquals(
                                1,
                                jdbc.queryForObject(
                                        "select count(*) from employees where id=?", Integer.class, employee));
                        assertFalse(status.isRollbackOnly());
                        return resolved;
                    });
                } finally {
                    TenantContext.clear();
                }
            };
            var first = pool.submit(work.apply(firstState));
            var second = pool.submit(work.apply(secondState));
            assertEquals(employee, first.get(20, TimeUnit.SECONDS));
            assertEquals(employee, second.get(20, TimeUnit.SECONDS));
        }
        assertEquals(
                1,
                jdbc.queryForObject(
                        "select count(*) from lark_user_mappings where " + identity + "=?", Integer.class, stable));
    }

    @Test
    void v38UpgradeCreatesMappingConstraintsAndPreservesEmployeeAndMigrationChecksums() {
        String database = "codex_lark_upgrade_" + id().replace("-", "");
        jdbc.execute("create database " + database);
        var source = new PGSimpleDataSource();
        source.setURL(DATABASE.getJdbcUrl());
        source.setDatabaseName(database);
        source.setUser(DATABASE.getUsername());
        source.setPassword(DATABASE.getPassword());
        Flyway.configure()
                .dataSource(source)
                .locations("classpath:db/migration/tenant")
                .target("38")
                .load()
                .migrate();
        var upgrade = new JdbcTemplate(source);
        var before = upgrade.queryForList("select version,checksum from flyway_schema_history order by installed_rank");
        UUID employee = UUID.randomUUID();
        upgrade.update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)
                values (?,?,'Upgrade','Fixture','HOURLY','ACTIVE',now(),0,'USD')
                """, employee, id() + "@upgrade.test");
        var latest = Flyway.configure()
                .dataSource(source)
                .locations("classpath:db/migration/tenant")
                .load();
        latest.migrate();
        assertTrue(latest.validateWithResult().validationSuccessful);
        assertEquals(
                before,
                upgrade.queryForList(
                        "select version,checksum from flyway_schema_history where version::int<=38 order by installed_rank"));
        assertEquals(employee, upgrade.queryForObject("select id from employees where id=?", UUID.class, employee));
        assertEquals(
                3,
                upgrade.queryForObject(
                        "select count(*) from pg_constraint where conrelid='lark_user_mappings'::regclass and contype in ('u','f')",
                        Integer.class));
        assertEquals(0, upgrade.queryForObject("select count(*) from lark_user_mappings", Integer.class));
    }

    private void forbiddenWithoutMapping(String open) throws Exception {
        callback()
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("LARK_EMPLOYEE_NOT_LINKED"));
        assertEquals(
                0, jdbc.queryForObject("select count(*) from lark_user_mappings where open_id=?", Integer.class, open));
    }
}
